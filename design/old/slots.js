// Mascot image slots.
// <div class="slot" data-slot="sniff-happy" data-mood="Happy, tail wagging" style="--w:132px"></div>
// If design/assets/mascot/<name>.png exists it is shown. If not, a labelled placeholder is drawn,
// so dropping a file into that folder is all it takes to fill a slot.
document.querySelectorAll(".slot[data-slot]").forEach(function (el) {
  var name = el.dataset.slot;
  var w = Math.round(el.getBoundingClientRect().width);
  var h = Math.round(el.getBoundingClientRect().height);
  var img = new Image();
  img.alt = el.dataset.mood || name;
  img.onload = function () {
    el.classList.remove("is-empty");
    el.replaceChildren(img);
  };
  img.onerror = function () {
    el.classList.add("is-empty");
    if (w < 72) {
      el.innerHTML = '<i class="ic ic-paw' + (w < 48 ? " sm" : "") + '"></i>';
      el.title = name + " " + w + "x" + h;
      return;
    }
    el.innerHTML =
      '<div class="slot-label"><i class="ic ic-paw"></i><b>' + name + ".png</b><span>" +
      w + " x " + h + "</span>" + (w >= 120 && el.dataset.mood ? "<span>" + el.dataset.mood + "</span>" : "") + "</div>";
  };
  img.src = "../assets/mascot/" + name + ".png";
});
