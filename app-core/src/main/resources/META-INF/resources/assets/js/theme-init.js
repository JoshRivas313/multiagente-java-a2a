// Se ejecuta antes de pintar para evitar el parpadeo de tema. Preferencia guardada > preferencia del sistema.
(function () {
  var theme = null;
  try { theme = localStorage.getItem('theme'); } catch (e) { /* almacenamiento no disponible */ }
  if (theme !== 'light' && theme !== 'dark') {
    theme = window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  }
  document.documentElement.setAttribute('data-theme', theme);
})();
