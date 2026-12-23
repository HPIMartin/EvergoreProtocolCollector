const chart = document.querySelector('[data-testid=stock-course] [data-testid=course-chart]')
if (chart === null) {
  return 'null'
}
const textOf = (testId) => {
  const label = chart.querySelector(`[data-testid=${testId}]`)
  return label === null ? null : label.textContent
}
const drawing = chart.querySelector('svg[role=img]')
const legended = [...chart.querySelectorAll('.course-chart__legend li')].map((entry) => ({
  name: entry.textContent.trim(),
  shape: entry.querySelector('.course-chart__point').firstElementChild.tagName,
  lineClass: entry.querySelector('line').getAttribute('class'),
}))
const lineNamed = (name) => {
  const entry = legended.find((legend) => legend.name === name)
  if (entry === undefined) {
    return { points: [], segments: [] }
  }
  return {
    points: [...drawing.querySelectorAll('svg.course-chart__point')]
      .filter((point) => point.firstElementChild.tagName === entry.shape)
      .map((point) => ({ x: point.getAttribute('x'), y: point.getAttribute('y') })),
    segments: [...drawing.querySelectorAll('line.course-chart__line')]
      .filter((segment) => segment.getAttribute('class') === entry.lineClass)
      .map((segment) => ({
        x1: segment.getAttribute('x1'),
        y1: segment.getAttribute('y1'),
        x2: segment.getAttribute('x2'),
        y2: segment.getAttribute('y2'),
      })),
  }
}
return JSON.stringify({
  first: textOf('course-chart-moment-first'),
  last: textOf('course-chart-moment-last'),
  top: textOf('course-chart-scale-top'),
  stadtlager: lineNamed('Stadtlager'),
  gildenlager: lineNamed('Gildenlager'),
})
