// Node.js 18+, no dependencies. Run with the directory containing full.csv and extra.csv.
import { existsSync, readFileSync, writeFileSync } from 'node:fs'
import { join } from 'node:path'
import assert from 'node:assert/strict'

const dir = process.argv[2] || 'build/wukong-check/comprehensive'
const scenarios = {
  dsl_single: 'DSL 逐个', dsl_varied: 'DSL 独立参数', move: '水平移动',
  alpha: '透明度', scale: '双轴缩放', rotation: '旋转', multi: 'Tween 逐个',
  shared: 'Tween 共享进度', matrix: 'Tween 共享矩阵', dsl_group: 'DSL 分组',
  dsl_matrix: 'DSL 共享矩阵', complex: '复杂编排'
}
const nativeFor = scenario => ['move', 'alpha', 'rotation', 'scale'].includes(scenario)
  ? 'ObjectAnimator' : scenario === 'complex' ? 'AnimatorSet' : 'ViewPropertyAnimator'
const engines = ['wukong', 'native']
const groups = new Map()
const key = (suite, scenario, views, duration, engine) => [suite, scenario, views, duration, engine].join('/')
const total = values => values.reduce((a, b) => a + b, 0)
const mean = values => total(values) / values.length
const round = value => Math.round(value * 10000) / 10000
const percentile = (sorted, q) => sorted[Math.ceil(q * sorted.length) - 1]
const asc = (a, b) => a - b

function load(suite) {
  const lines = readFileSync(join(dir, suite + '.csv'), 'utf8').replace(/^\uFEFF/, '').trim().split(/\r?\n/)
  assert.equal(lines.shift(), 'scenario,views,duration_ms,round,order,engine,elapsed_ms,cpu_ms,allocated_kib,launch_ns,gc,errors,frame_gaps_ns')
  for (const line of lines) {
    const fields = line.split(',')
    assert.equal(fields.length, 13, 'Incomplete record')
    const [scenario, views, duration, iteration, order, engine, elapsed, cpu, alloc, launch, gc, errors, raw] = fields
    const id = key(suite, scenario, views, duration, engine)
    const gaps = raw.split('|').map(x => Number(x) / 1e6)
    assert.ok(gaps.length > 0 && gaps.every(gap => gap > 0 && Number.isFinite(gap)), 'Invalid frames at ' + id)
    assert.equal(errors, '0', 'Endpoint errors at ' + id)
    for (const x of [elapsed, cpu, alloc, launch, gc]) assert.ok(x !== '' && Number.isFinite(+x), 'Unexpected metric at ' + id)
    assert.ok(+launch > 0 && +cpu > 0 && +elapsed > 0, 'Nonpositive duration at ' + id)
    const runs = groups.get(id) || []
    assert.equal(+iteration, runs.length + 1, 'Duplicate or missing round at ' + id)
    assert.equal(+order, (engine === 'native') === (+iteration % 2 === 0) ? 1 : 2, 'Unbalanced order at ' + id)
    runs.push({ elapsed: +elapsed, cpu: +cpu, alloc: +alloc, launch: +launch / 1e6, gc: +gc, gaps })
    groups.set(id, runs)
  }
}

function summarize(runs) {
  const avg = prop => mean(runs.map(run => run[prop]))
  const gaps = runs.flatMap(run => run.gaps).sort(asc)
  const slow = gaps.filter(ms => ms > 24).length
  const frame = mean(runs.map(run => mean(run.gaps)))
  const launches = runs.map(r => r.launch).sort(asc)
  return Object.fromEntries(Object.entries({
    n: runs.length, frames: gaps.length, fps: 1000 / frame, frame,
    p95: percentile(gaps, .95), p99: percentile(gaps, .99), max: gaps[gaps.length - 1],
    slow, slowPct: 100 * slow / gaps.length, jank: slow / runs.length,
    elapsed: avg('elapsed'), cpu: avg('cpu'), alloc: avg('alloc'),
    launch: avg('launch'), launchMax: launches[launches.length - 1],
    gc: total(runs.map(r => r.gc)), first: mean(runs.map(run => run.gaps[0]))
  }).map(([k, v]) => [k, round(v)]))
}

// 设备可能按应用动态调整回调频率，按间隔分布统计，单独观察启动和收尾。
const cadence = [[
  'suite', 'scenario', 'views', 'duration_ms', 'engine', 'n', 'intervals',
  'lt12_5ms', 'from12_5to24ms', 'over24ms', 'first_over24', 'interior_over24', 'last_over24',
  'interior_runs', 'interior_fps', 'interior_p95_ms', 'interior_p99_ms', 'rounds_over24'
]]
function recordCadence(id, runs) {
  const gaps = runs.flatMap(r => r.gaps)
  const slow = xs => xs.filter(ms => ms > 24).length
  const short = gaps.filter(ms => ms < 12.5).length
  const long = slow(gaps)
  const middle = runs.map(r => r.gaps.slice(1, -1)).filter(xs => xs.length)
  const inside = middle.flat().sort(asc)
  const first = slow(runs.map(r => r.gaps[0]))
  const last = slow(runs.filter(r => r.gaps.length > 1).map(r => r.gaps.at(-1)))
  assert.equal(first + slow(inside) + last, long)
  cadence.push([
    ...id, runs.length, gaps.length, short, gaps.length - short - long, long,
    first, slow(inside), last, middle.length,
    inside.length ? round(1000 / mean(middle.map(mean))) : '',
    inside.length ? round(percentile(inside, .95)) : '',
    inside.length ? round(percentile(inside, .99)) : '',
    runs.filter(r => r.gaps.some(ms => ms > 24)).length
  ])
}

const cases = []
function add(suite, scenario, views, duration, n) {
  const result = { suite, scenario, views, duration, nativeType: nativeFor(scenario) }
  for (const engine of engines) {
    const id = key(suite, scenario, views, duration, engine)
    const runs = groups.get(id)
    assert.equal(runs?.length, n, 'Incomplete case ' + id)
    result[engine] = summarize(runs)
    recordCadence([suite, scenario, views, duration, engine], runs)
    groups.delete(id)
  }
  cases.push(result)
}

load('full')
load('extra')
for (const count of [10, 100, 1000, 2000, 3000]) {
  for (const scenario of Object.keys(scenarios)) add('full', scenario, count, 600, 4)
}
for (const count of [1000, 3000]) {
  for (const scenario of ['dsl_single', 'dsl_varied']) {
    for (const ms of [150, 600, 1000]) add('extra', scenario, count, ms, ms === 600 ? 12 : 4)
  }
}
assert.equal(groups.size, 0, 'Unexpected samples')
const keys = Object.keys(cases[0].wukong)
const csv = [['suite','scenario','views','duration_ms','engine','native_type',...keys].join(',')]
for (const c of cases) {
  for (const engine of engines) {
    csv.push([c.suite, c.scenario, c.views, c.duration, engine, c.nativeType, ...keys.map(k => c[engine][k])].join(','))
  }
}
writeFileSync(join(dir, 'summary.csv'), csv.join('\n') + '\n')
writeFileSync(join(dir, 'cadence.csv'), cadence.map(row => row.join(',')).join('\n') + '\n')
function lifecycleStats() {
  const path = join(dir, 'lifecycle.csv')
  if (!existsSync(path)) return []
  const lines = readFileSync(path, 'utf8').trim().split(/\r?\n/)
  assert.equal(lines.length, 151, 'Incomplete lifecycle test')
  const data = lines.slice(1).map(line => line.split(',').map(Number))
  return [1, 10, 100, 1000, 3000].map(count => {
    const subset = data.filter(row => row[0] === count)
    assert.equal(subset.length, 30)
    assert.ok(subset.every((row, i) => row[1] === i + 1 && row.length === 8 && row.every(Number.isFinite)))
    const phases = [2, 3, 4, 5, 6].map(column => {
      const times = subset.map(row => row[column] / 1e6).sort(asc)
      return [round((times[14] + times[15]) / 2), round(percentile(times, .95))]
    })
    return { count, phases }
  })
}
const lifecycle = lifecycleStats()
const template = readFileSync(new URL('./report.html', import.meta.url), 'utf8')
const data = JSON.stringify({ scenarios, cases, lifecycle }).replaceAll('<', '\\u003c')
writeFileSync(join(dir, 'performance.html'), template.replace('/*__DATA__*/', () => data))
const sum = k => total(cases.map(c => c.wukong[k] + c.native[k]))
console.log(cases.length, 'case pairs,', sum('n'), 'runs,', sum('frames'), 'frame intervals, 0 endpoint errors')
