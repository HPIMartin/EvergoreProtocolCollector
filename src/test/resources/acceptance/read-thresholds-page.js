const content = document.querySelector('[data-testid=page-content]')
return JSON.stringify({
  text: content === null ? '' : content.innerText,
  rows: [...document.querySelectorAll('[data-testid=threshold-row]')].map((row) => [
    ...[...row.children].slice(0, 3).map((cell) => cell.textContent),
    row.querySelector('input').value,
  ]),
})
