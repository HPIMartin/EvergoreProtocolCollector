const cellsOf = (row) => [...row.children].map((cell) => cell.textContent)
return JSON.stringify(
  [...document.querySelectorAll('[data-testid=stock-course]')].map((course) => {
    const table = course.closest('table')
    const heading = course.querySelector('[data-testid=stock-course-heading]')
    const itemRow = course.previousElementSibling
    const period = course.querySelector('[data-testid=switch-course-period]')
    const options = period === null ? [] : [...period.querySelectorAll('label')]
    return {
      table: table === null ? '' : table.getAttribute('data-testid'),
      heading: heading === null ? '' : heading.textContent,
      text: course.innerText,
      readings: [...course.querySelectorAll('[data-testid=stock-course-reading]')].map(cellsOf),
      itemRow: itemRow !== null && itemRow.matches('[data-testid=stock-row]') ? cellsOf(itemRow) : [],
      period:
        period === null
          ? null
          : {
              legend: period.querySelector('legend').textContent,
              options: options.map((option) => option.textContent.trim()),
              chosen: options.filter((option) => option.querySelector('input').checked).map((option) => option.textContent.trim()),
            },
      charted: course.querySelector('[data-testid=course-chart]') !== null,
    }
  }),
)
