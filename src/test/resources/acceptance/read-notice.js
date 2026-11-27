const content = document.querySelector('[data-testid=page-content]')
const notice = document.querySelector('[data-testid=usage-notice]')
return JSON.stringify({
  text: notice?.querySelector('[data-testid=usage-notice-text]')?.textContent ?? null,
  buttons: [...(notice?.querySelectorAll('button') ?? [])].map((button) => button.textContent.trim()),
  pageButtons: [...(content?.querySelectorAll('button') ?? [])].map((button) => button.textContent.trim()),
})
