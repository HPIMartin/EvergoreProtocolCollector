const content = document.querySelector('[data-testid=page-content]')
const rowsOf = (testId) => {
  const table = document.querySelector(`[data-testid=${testId}]`)
  return table === null
    ? []
    : [...table.querySelectorAll('[data-testid=stock-row]')].map((row) => [...row.children].map((cell) => cell.textContent))
}
return JSON.stringify({
  text: content === null ? '' : content.innerText,
  stadtlager: rowsOf('stadtlager'),
  gildenlager: rowsOf('gildenlager'),
  warnings: rowsOf('warnings'),
})
