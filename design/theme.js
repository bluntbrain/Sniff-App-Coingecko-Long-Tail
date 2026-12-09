// Picks the theme before the page paints.
// Add ?theme=light or ?theme=dark to any screen; with neither, it follows the device setting.
(function () {
  var asked = new URLSearchParams(location.search).get("theme");
  var theme = asked || (matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light");
  document.documentElement.dataset.theme = theme;
  if (!asked) return;
  // Keep the chosen theme when moving between screens.
  document.addEventListener("DOMContentLoaded", function () {
    document.querySelectorAll('a[href$=".html"], iframe[src$=".html"]').forEach(function (el) {
      var attr = el.tagName === "IFRAME" ? "src" : "href";
      el.setAttribute(attr, el.getAttribute(attr) + "?theme=" + theme);
    });
  });
})();
