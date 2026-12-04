import { ref } from 'vue'

const THEME_KEY = 'netboard.theme'

function preferredDark(): boolean {
  const stored = localStorage.getItem(THEME_KEY)
  if (stored === 'dark') {
    return true
  }
  if (stored === 'light') {
    return false
  }
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false
}

export const isDark = ref(preferredDark())

export function applyTheme(): void {
  document.documentElement.classList.toggle('dark', isDark.value)
  document.documentElement.style.colorScheme = isDark.value ? 'dark' : 'light'
}

export function toggleTheme(): void {
  isDark.value = !isDark.value
  localStorage.setItem(THEME_KEY, isDark.value ? 'dark' : 'light')
  applyTheme()
}

applyTheme()