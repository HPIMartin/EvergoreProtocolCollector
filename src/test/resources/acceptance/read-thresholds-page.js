const content = document.querySelector('[data-testid=page-content]')
const rows = [...document.querySelectorAll('[data-testid=threshold-row]')]
const itemCellsOf = (row) => [...row.children].slice(0, 3).map((cell) => cell.textContent)
const tickOf = (row) => {
  const tick = row.querySelector('input[type=checkbox]')
  return tick === null ? '' : tick.checked ? 'ja' : 'nein'
}
return JSON.stringify({
  text: content === null ? '' : content.innerText,
  rows: rows.map((row) => [...itemCellsOf(row), row.querySelector('input[type=text]').value]),
  choices: rows.map((row) => [...itemCellsOf(row), tickOf(row)]),
})
