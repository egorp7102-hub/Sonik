const $ = id => document.getElementById(id);
function fit() {
  const app = $("app");
  app.style.transform = `scale(${innerWidth / 1672}, ${innerHeight / 941})`;
}
addEventListener("resize", fit); fit();

function send(action, value) {
  if (window.pywebview) window.pywebview.api.send(action, value === undefined ? null : value);
}
document.querySelectorAll("[data-do]").forEach(b => b.addEventListener("click", () => send(b.dataset.do)));
$("mc").addEventListener("change", e => send("version", e.target.value));
$("profile").addEventListener("change", e => send("profile", e.target.value));

// Свой пиксельный пейзаж из кубиков (banner.png рядом с этим файлом заменяет его)
function scene(canvas, seed, moon) {
  const c = canvas.getContext("2d"), w = canvas.width, h = canvas.height;
  const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
  const sky = c.createLinearGradient(0, 0, w, h);
  sky.addColorStop(0, "#0e0530"); sky.addColorStop(.65, "#3a1384"); sky.addColorStop(1, "#7a22d8");
  c.fillStyle = sky; c.fillRect(0, 0, w, h);
  for (let i = 0; i < w / 9; i++) { c.fillStyle = rnd() > .8 ? "#d9b8ff" : "#6d45c4"; c.fillRect(rnd() * w, rnd() * h * .6, 3, 3); }
  if (moon) { c.shadowColor = "#c98cff"; c.shadowBlur = 40; c.fillStyle = "#dcb6ff"; c.fillRect(w * moon, h * .16, w * .062, w * .062); c.shadowBlur = 0; }
  const size = Math.max(8, Math.round(w / 70));
  [[.55, "#2c1070"], [.7, "#1d0a4e"], [.85, "#10052f"]].forEach(([base, color]) => {
    let top = h * base;
    for (let x = 0; x < w; x += size) {
      top = Math.min(h * (base + .1), Math.max(h * (base - .22), top + (Math.floor(rnd() * 3) - 1) * size));
      c.fillStyle = color; c.fillRect(x, top, size, h - top);
      c.fillStyle = "#8a35e855"; c.fillRect(x, top, size - 1, 4);
    }
  });
}
scene($("art"), 41, .55);
scene($("thumb"), 7, .62);
const banner = new Image();
banner.onload = () => $("art").getContext("2d").drawImage(banner, 0, 0, 1388, 333);
banner.src = "banner.png";

function options(select, values, current) {
  select.replaceChildren(...values.map(v => new Option(v, v, false, v === current)));
}
window.render = s => {
  options($("mc"), s.versions, s.mc);
  options($("profile"), s.profiles, s.profile);
  $("status").textContent = s.status;
  $("dot").style.background = s.color;
  $("bar").style.width = s.progress + "%";
  $("fabric").textContent = s.fabric ? "✔ Fabric: установлен" : "Fabric установится при запуске";
  $("fabric").style.color = s.fabric ? "#4ade80" : "#cdbdf5";
  $("health").textContent = s.error ? "⚠ Есть ошибка, смотри журнал" : s.busy ? "⏳ Идёт работа..." : "✔ Лаунчер готов";
  $("health").style.color = s.error ? "#f87171" : "#4ade80";
  $("info").textContent = `Версия лаунчера: ${s.app}\nВерсия Minecraft: ${s.mc}`;
  $("newsTitle").textContent = `Обновление Aura Client ${s.app}`;
  $("newsText").textContent = s.news;
  $("ach").textContent = `Открыто: ${s.achievements}`;
  ["play", "download", "mc", "profile"].forEach(id => $(id).disabled = s.busy);
};

// web/background.png: своя картинка на весь фон, панели становятся полупрозрачными
const back = new Image();
back.onload = () => {
  $("app").style.background = 'linear-gradient(#0c042488, #0c0424bb), url("background.png") center / cover';
  document.querySelector("aside").style.background = "#0d0426cc";
  document.querySelectorAll(".card").forEach(card => card.style.background = "#140835cc");
  $("hero").style.display = "none";
};
back.src = "background.png";
