// Clones the one screen template into a light and a dark phone, and fills the swatches from the CSS variables.
const names = [["bg","Background"],["surface","Surface"],["text","Text"],["primary","Primary"],["safe","Safe"],["careful","Careful"],["danger","Danger"]];
document.querySelectorAll(".col").forEach((col) => {
  const phone = col.querySelector(".phone");
  phone.append(document.getElementById("screen").content.cloneNode(true));
  const cs = getComputedStyle(phone);
  col.querySelector(".swatches").innerHTML = names.map(([k, n]) => {
    const v = cs.getPropertyValue("--" + k).trim();
    return `<div class="sw"><i style="background:${v}"></i><b>${n}</b><span>${v}</span></div>`;
  }).join("");
});
