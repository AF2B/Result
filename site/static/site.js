// Copy buttons and search. Every page reads and links without this script.
"use strict";

const COPIED_MS = 1500;
const MAX_RESULTS = 8;
const EXCERPT_CHARS = 110;

for (const caption of document.querySelectorAll(".code figcaption")) {
  const figure = caption.parentElement;
  if (figure.dataset.kind === "output" || figure.dataset.kind === "compiler") continue;
  const button = document.createElement("button");
  button.type = "button";
  button.className = "copy";
  button.textContent = "Copy";
  button.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(figure.querySelector("code").textContent);
      button.textContent = "Copied";
    } catch {
      button.textContent = "Not copied";
    }
    setTimeout(() => { button.textContent = "Copy"; }, COPIED_MS);
  });
  caption.append(button);
}

const search = document.querySelector(".search");
const input = search.querySelector("input");
const results = search.querySelector("ol");
const root = search.dataset.root;
let entries;

const load = () => {
  entries ??= fetch(`${root}search.json`).then((answer) => {
    if (!answer.ok) throw new Error(`search.json answered ${answer.status}`);
    return answer.json();
  });
  return entries;
};

// A word in the title counts most, then in the heading, then in the text.
const score = (entry, words) => {
  const title = entry.title.toLowerCase();
  const heading = entry.heading.toLowerCase();
  const text = entry.text.toLowerCase();
  let total = 0;
  for (const word of words) {
    const points = (title.includes(word) ? 4 : 0) + (heading.includes(word) ? 6 : 0)
      + (text.includes(word) ? 1 : 0);
    if (points === 0) return 0;
    total += points;
  }
  return total;
};

const excerpt = (text, word) => {
  const start = Math.max(0, text.toLowerCase().indexOf(word) - 30);
  return (start > 0 ? "… " : "") + text.slice(start, start + EXCERPT_CHARS);
};

const item = (entry, words) => {
  const line = document.createElement("li");
  const link = document.createElement("a");
  const name = document.createElement("b");
  const detail = document.createElement("span");
  link.href = `${root}${entry.slug}/${entry.anchor ? `#${entry.anchor}` : ""}`;
  link.addEventListener("click", () => { results.hidden = true; });
  name.textContent = entry.heading === entry.title ? entry.title : `${entry.title}: ${entry.heading}`;
  detail.textContent = excerpt(entry.text, words[0]);
  link.append(name, detail);
  line.append(link);
  return line;
};

const message = (text) => {
  const line = document.createElement("li");
  const paragraph = document.createElement("p");
  paragraph.textContent = text;
  line.append(paragraph);
  return line;
};

const show = async () => {
  const query = input.value;
  const words = query.toLowerCase().split(/\s+/).filter(Boolean);
  if (words.length === 0) {
    results.hidden = true;
    return;
  }
  let found;
  try {
    found = (await load())
      .map((entry) => ({ entry, points: score(entry, words) }))
      .filter(({ points }) => points > 0)
      .sort((left, right) => right.points - left.points)
      .slice(0, MAX_RESULTS)
      .map(({ entry }) => item(entry, words));
  } catch {
    entries = undefined;
    found = [message("The search did not load. Try again.")];
  }
  if (input.value !== query) return;
  results.replaceChildren(...(found.length > 0 ? found : [message(`Nothing about “${query.trim()}”.`)]));
  results.hidden = false;
};

search.hidden = false;
input.addEventListener("input", show);
input.addEventListener("focus", show);
search.addEventListener("focusout", (event) => {
  if (!search.contains(event.relatedTarget)) results.hidden = true;
});
search.addEventListener("keydown", (event) => {
  const links = [...results.querySelectorAll("a")];
  const at = links.indexOf(document.activeElement);
  if (event.key === "Escape") {
    results.hidden = true;
    input.blur();
  } else if (event.key === "ArrowDown" && links.length > 0) {
    event.preventDefault();
    links[Math.min(at + 1, links.length - 1)].focus();
  } else if (event.key === "ArrowUp" && at >= 0) {
    event.preventDefault();
    (at === 0 ? input : links[at - 1]).focus();
  } else if (event.key === "Enter" && at < 0 && links.length > 0) {
    links[0].click();
  }
});
document.addEventListener("keydown", (event) => {
  const typing = /^(INPUT|TEXTAREA|SELECT)$/.test(document.activeElement.tagName);
  if (event.key === "/" && !typing) {
    event.preventDefault();
    input.focus();
  }
});

// On a wide screen the guides are a column; on a narrow one they open on demand.
const guides = document.querySelector("details.guides");
if (guides) {
  const wide = matchMedia("(min-width: 901px)");
  const fit = () => { guides.open = wide.matches; };
  wide.addEventListener("change", fit);
  fit();
}
