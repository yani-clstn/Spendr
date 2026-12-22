// Draws the sidebar and top bar, checks the session, and holds small helpers used by every page.

const ICON_PATHS = {
  overview: '<path d="M3 11l9-8 9 8v10h-6v-6H9v6H3z"/>',
  expenses: '<path d="M5 3h14v18l-3-2-2 2-2-2-2 2-2-2-3 2z"/><path d="M9 8h6M9 12h6"/>',
  budgets: '<circle cx="12" cy="12" r="9"/><path d="M12 3v9l7 5"/>',
  coach: '<path d="M9 18h6M10 21h4M8 14a6 6 0 1 1 8 0c-1 1-1 2-1 4H9c0-2 0-3-1-4z"/>',
  recurring: '<path d="M4 12a8 8 0 0 1 14-5l2 2M20 4v5h-5M20 12a8 8 0 0 1-14 5l-2-2M4 20v-5h5"/>',
  settings: '<path d="M4 6h9M17 6h3M4 12h3M11 12h9M4 18h9M17 18h3"/><circle cx="15" cy="6" r="2"/><circle cx="9" cy="12" r="2"/><circle cx="15" cy="18" r="2"/>',
  signout: '<path d="M10 4H4v16h6M15 8l4 4-4 4M19 12H9"/>',
  menu: '<path d="M4 6h16M4 12h16M4 18h16"/>',
  wallet: '<path d="M4 6h14v4M4 6v13h16v-9H4M16 14.5h1"/>',
  coins: '<circle cx="9" cy="9" r="6"/><path d="M15.5 9.5a6 6 0 1 1-6 6"/>',
  calendar: '<path d="M4 6h16v5M4 6v14h7M8 3v5M16 3v5M4 11h7"/><circle cx="17" cy="17" r="4.5"/><path d="M17 15v2l1.5 1"/>',
  flame: '<path d="M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-2 1-4 3-5 0 2 1 3 2 3 1-3-1-5 1-9z"/>',
  bell: '<path d="M6 17V10a6 6 0 0 1 12 0v7l2 1H4zM10 21h4"/>',
  target: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>',
  trend: '<path d="M4 4v16h16M7 15l4-5 3 3 5-7"/>',
  edit: '<path d="M4 20l1-4L16 5l3 3L8 19zM14 7l3 3"/>',
  trash: '<path d="M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5"/>',
  refresh: '<path d="M20 12a8 8 0 1 1-2.5-5.8L20 8M20 3v5h-5"/>',
  swap: '<path d="M4 8h15l-3-3M20 16H5l3 3"/>',
  user: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1-5 4-6 8-6s7 1 8 6"/>',
  data: '<ellipse cx="12" cy="6" rx="7" ry="3"/><path d="M5 6v12c0 4 14 4 14 0V6M5 12c0 4 14 4 14 0"/>'
};

function icon(name) {
  const span = document.createElement("span");
  // ICON_PATHS is fixed text from this file, so innerHTML is safe here
  span.innerHTML = `<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8"
    stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICON_PATHS[name]}</svg>`;
  return span.firstElementChild;
}

/** Creates an element. Children may be text or elements; text is never treated as HTML. */
function el(tag, className, ...children) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  node.append(...children.filter((child) => child !== null && child !== undefined));
  return node;
}

const byId = (id) => document.getElementById(id);

const SECTIONS = [
  ["overview", "Overview", "/index.html"],
  ["expenses", "Expenses", "/expenses.html"],
  ["budgets", "Budgets", "/budgets.html"],
  ["coach", "Smart Coach", "/coach.html"],
  ["recurring", "Recurring", "/recurring.html"],
  ["settings", "Settings", "/settings.html"]
];

/** Returns the signed-in user, or null when the page cannot continue. */
async function startPage() {
  document.querySelectorAll("[data-icon]").forEach((node) => node.prepend(icon(node.dataset.icon)));

  const res = await api("/api/auth/me");
  if (redirectIfSignedOut(res)) return null;
  drawLayout(res.ok ? res.data : null);
  if (!res.ok) {
    showError(res, "Could not load your account.");
    return null;
  }
  await loadMoney();
  return res.data;
}

function drawLayout(user) {
  const nav = el("nav", "nav");
  nav.setAttribute("aria-label", "Sections");
  for (const [key, title, href] of SECTIONS) {
    const link = el("a", "", icon(key), title);
    link.href = href;
    if (key === document.body.dataset.page) link.setAttribute("aria-current", "page");
    nav.append(link);
  }

  const sidebar = el("aside", "sidebar");
  sidebar.id = "sidebar";
  if (user) {
    const initials = user.name.split(/\s+/).map((word) => Array.from(word)[0]).slice(0, 2).join("").toUpperCase();
    const name = el("div", "student-name", user.name);
    name.id = "studentName";
    sidebar.append(el("div", "student",
      el("div", "student-initials", initials),
      el("div", "", name, el("div", "student-type", user.guest ? "Guest" : "Student Account"))));
  }
  sidebar.append(nav);

  const bottom = el("div", "sidebar-bottom nav");
  if (user && user.guest) {
    const save = el("a", "", icon("user"), "Save as Account");
    save.href = "/signup.html";
    bottom.append(save);
  }
  const signOut = el("button", "signout", icon("signout"), "Sign Out");
  signOut.type = "button";
  signOut.addEventListener("click", () => signOutNow(user));
  bottom.append(signOut);
  sidebar.append(bottom);

  const menuButton = el("button", "menu-btn", icon("menu"));
  menuButton.type = "button";
  menuButton.setAttribute("aria-label", "Menu");
  menuButton.setAttribute("aria-controls", "sidebar");
  menuButton.setAttribute("aria-expanded", "false");
  const shade = el("div", "shade");
  const setMenu = (open) => {
    document.body.classList.toggle("menu-open", open);
    menuButton.setAttribute("aria-expanded", String(open));
  };
  menuButton.addEventListener("click", () => setMenu(!document.body.classList.contains("menu-open")));
  shade.addEventListener("click", () => setMenu(false));
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") setMenu(false);
  });

  const logo = el("img");
  logo.src = "/assets/Spendr.png";
  logo.alt = "";
  const brand = el("a", "brand", logo, "Spendr");
  brand.href = "/index.html";
  const topbar = el("header", "topbar", menuButton, brand);
  const tools = document.querySelector("[data-topbar]");
  if (tools) {
    tools.classList.add("topbar-tools");
    topbar.append(tools);
  }

  document.body.prepend(topbar, sidebar, shade);
}

async function signOutNow(user) {
  if (user && user.guest && !(await confirmDialog(
      "Sign out of Guest Mode?", "Your guest records cannot be opened again. Save as Account keeps them.", "Sign Out"))) {
    return;
  }
  const res = await api("/api/auth/logout", "POST");
  if (!res.ok) {
    showError(res, "Could not sign out.");
    return;
  }
  window.location.href = "/login.html";
}

/** Returns true if the session has ended and the page is moving to the sign-in page. */
function redirectIfSignedOut(res) {
  if (res.status !== 401) return false;
  window.location.replace("/login.html");
  return true;
}

/** Shows a failed response at the top of the page, or clears the message when called with null. */
function showError(res, fallback) {
  byId("pageError").textContent = res ? res.data.error || fallback : "";
  if (res) window.scrollTo({ top: 0 });
}

/** Asks before something that cannot be undone. Resolves to true or false. */
function confirmDialog(title, message, okLabel) {
  return new Promise((resolve) => {
    const cancel = el("button", "btn", "Cancel");
    const ok = el("button", "btn btn-danger", okLabel);
    const dialog = el("dialog", "", el("h2", "", title), el("p", "", message),
      el("div", "dialog-actions", cancel, ok));
    dialog.setAttribute("aria-label", title);
    cancel.addEventListener("click", () => dialog.close());
    ok.addEventListener("click", () => dialog.close("ok"));
    dialog.addEventListener("close", () => {
      dialog.remove();
      resolve(dialog.returnValue === "ok");
    });
    document.body.append(dialog);
    dialog.showModal();
  });
}

// toISOString() uses UTC, which is still yesterday before 8am in Taiwan
function localDateString(date = new Date()) {
  const month = String(date.getMonth() + 1).padStart(2, "0");
  const day = String(date.getDate()).padStart(2, "0");
  return `${date.getFullYear()}-${month}-${day}`;
}

function monthTitle(month) {
  const [year, number] = month.split("-").map(Number);
  return new Date(year, number - 1, 1).toLocaleDateString("en-US", { month: "long", year: "numeric" });
}

const CATEGORIES = ["Food", "Transportation", "School", "Shopping", "Entertainment", "Others"];

/** Fills a category dropdown. firstLabel adds an option with an empty value. */
function fillCategories(select, firstLabel) {
  if (firstLabel) select.append(new Option(firstLabel, ""));
  for (const category of CATEGORIES) select.append(new Option(category, category));
}

function iconButton(name, label, onClick) {
  const button = el("button", "btn btn-icon", icon(name));
  button.type = "button";
  button.title = label;
  button.setAttribute("aria-label", label);
  button.addEventListener("click", onClick);
  return button;
}

/** A progress bar. level is OK, WARN or HIGH. */
function progressBar(percent, level, label) {
  const fill = el("span");
  fill.style.width = `${Math.min(100, Math.max(0, percent))}%`;
  const bar = el("div", `bar ${level === "HIGH" ? "over" : level === "WARN" ? "warn" : ""}`, fill);
  bar.setAttribute("role", "img");
  bar.setAttribute("aria-label", `${label}: ${percent}%`);
  return bar;
}

function setBadge(id, text, status) {
  byId(id).className = text ? `badge badge-${status}` : "";
  byId(id).textContent = text;
}

function pacingText(percent) {
  if (percent === 0) return "Pacing exactly on your monthly target.";
  return `Pacing ${Math.abs(percent)}% ${percent > 0 ? "under" : "over"} your monthly target.`;
}
