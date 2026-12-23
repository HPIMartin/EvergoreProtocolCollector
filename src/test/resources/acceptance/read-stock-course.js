const cellsOf = (row) => [...row.children].map((cell) => cell.textContent)
return JSON.stringify(
  [...document.querySelectorAll('[data-testid=stock-course]')].map((course) => {
    const table = course.closest('table')
    const heading = course.querySelector('[data-testid=stock-course-heading]')
    const itemRow = course.previousElementSibling
    return {
      table: table === null ? '' : table.getAttribute('data-testid'),
      heading: heading === null ? '' : heading.textContent,
      text: course.innerText,
      readings: [...course.querySelectorAll('[data-testid=stock-course-reading]')].map(cellsOf),
      itemRow: itemRow !== null && itemRow.matches('[data-testid=stock-row]') ? cellsOf(itemRow) : [],
    }
  }),
)
