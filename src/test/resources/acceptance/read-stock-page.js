const content = document.querySelector('[data-testid=page-content]')
const tableOf = (testId) => document.querySelector(`[data-testid=${testId}]`)
const cellsOf = (row) => [...row.children].map((cell) => cell.textContent)
const rowsOf = (testId) => {
  const table = tableOf(testId)
  return table === null ? [] : [...table.querySelectorAll('[data-testid=stock-row]')].map(cellsOf)
}
const groupedRowsOf = (testId) => {
  const table = tableOf(testId)
  return table === null
    ? []
    : [...table.querySelectorAll('tbody')].flatMap((group) => {
        let category = ''
        return [...group.children].flatMap((row) => {
          if (row.matches('[data-testid=stock-category]')) {
            category = row.textContent
            return []
          }
          return row.matches('[data-testid=stock-row]') ? [[category, ...cellsOf(row)]] : []
        })
      })
}
const headingsOf = (testId) => {
  const table = tableOf(testId)
  return table === null ? [] : [...table.querySelectorAll('[data-testid=stock-category]')].map((heading) => heading.textContent)
}
return JSON.stringify({
  text: content === null ? '' : content.innerText,
  stadtlager: groupedRowsOf('stadtlager'),
  gildenlager: groupedRowsOf('gildenlager'),
  warnings: rowsOf('warnings'),
  stadtlagerHeadings: headingsOf('stadtlager'),
  gildenlagerHeadings: headingsOf('gildenlager'),
})
