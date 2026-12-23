const chart = document.querySelector('[data-testid=stock-course] [data-testid=course-chart]')
if (chart === null) {
  return 'null'
}
const textsOf = (selector) => [...chart.querySelectorAll(selector)].map((label) => label.textContent)
const textOf = (testId) => {
  const label = chart.querySelector(`[data-testid=${testId}]`)
  return label === null ? null : label.textContent
}
return JSON.stringify({
  quantities: textsOf('.course-chart__scale .course-chart__label'),
  top: textOf('course-chart-scale-top'),
  foot: textOf('course-chart-scale-foot'),
  moments: textsOf('.course-chart__moments .course-chart__label'),
  drawingText: chart.querySelector('svg[role=img]').textContent,
})
