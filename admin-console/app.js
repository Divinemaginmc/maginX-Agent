const SUPABASE = "https://ykutypzblaanhvxzrmar.supabase.co";
// Publishable/anon key only. Never place the service-role key in this static client.
const API_KEY = "sb_publishable_AsnfV4X9pxGyUzEoa8h8yA_pJvjLh4W";
const SESSION_KEY = "maginx-admin-session";
const app = document.querySelector("#app");
const toast = document.querySelector("#toast");
const state = { token: sessionStorage.getItem(SESSION_KEY) || "", email: "", tab: "overview", page: 0, search: "" };
let toastTimer;

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}
function button(text, cls = "btn", action) {
  const node = el("button", cls, text);
  node.type = "button";
  if (action) node.addEventListener("click", action);
  return node;
}
function notify(message, error = false) {
  toast.textContent = message;
  toast.className = error ? "show error" : "show";
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => { toast.className = ""; }, 3600);
}
function clearSession() {
  state.token = "";
  state.email = "";
  sessionStorage.removeItem(SESSION_KEY);
  renderLogin();
}
async function rpc(name, args = {}, token = state.token) {
  const response = await fetch(`${SUPABASE}/rest/v1/rpc/${name}`, {
    method: "POST",
    headers: { apikey: API_KEY, "Content-Type": "application/json" },
    body: JSON.stringify({ ...args, ...(token ? { p_tok: token } : {}) }),
    credentials: "omit",
    cache: "no-store",
  });
  let data;
  try { data = await response.json(); } catch { throw new Error(`Service returned ${response.status}`); }
  if (!response.ok) throw new Error(data.message || `Service returned ${response.status}`);
  if (data?.ok === false) {
    if (data.error === "admin_required") throw new Error("Admin access is not enabled for this account.");
    throw new Error(errorText(data.error));
  }
  return data;
}
function errorText(code) {
  return ({ credentials: "Email or password is incorrect.", locked: "Too many sign-in attempts. Try again later.",
    invalid_email: "Enter a valid email address.", account_required: "That email must already have an active Magin X account.",
    already_admin: "That address already has admin access.", last_admin: "The last admin cannot be removed.",
    admin_protected: "Admin accounts are protected from suspension.", self_action_blocked: "You cannot suspend your own account.",
    invalid_announcement: "Add a title and a message (up to 120 and 3,000 characters).", not_found: "That item no longer exists." })[code] || "The request could not be completed.";
}
async function login(email, password) {
  const result = await rpc("magin_id_login", { p_email: email.trim().toLowerCase(), p_password: password }, "");
  const token = result?.token;
  if (typeof token !== "string" || !token.startsWith("mxs_")) throw new Error("Sign-in response was invalid.");
  state.token = token;
  sessionStorage.setItem(SESSION_KEY, token);
  const me = await rpc("mx_me", {}, token);
  state.email = me.email || email.trim().toLowerCase();
  try { await rpc("mx_admin_stats", {}, token); }
  catch (error) { clearSession(); throw error; }
}
function renderLogin(message = "") {
  app.replaceChildren();
  const page = el("main", "auth-page");
  const card = el("section", "auth-card");
  const logo = el("div", "brand-lockup");
  const mark = el("img", "brand-mark"); mark.src = "./maginx.svg"; mark.alt = "";
  const word = el("div", "brand-copy"); word.append(el("strong", "", "Magin X"), el("span", "", "Admin console"));
  logo.append(mark, word);
  card.append(logo, el("p", "eyebrow", "PRIVATE OPERATIONS"), el("h1", "", "Welcome back."),
    el("p", "muted", "Sign in with your Magin ID. Only explicitly allowlisted accounts can access the console."));
  const form = el("form", "login-form");
  const emailLabel = el("label", "field-label", "Magin ID email");
  const email = el("input", "field"); email.type = "email"; email.autocomplete = "username"; email.required = true; email.placeholder = "you@example.com";
  const passwordLabel = el("label", "field-label", "Password");
  const password = el("input", "field"); password.type = "password"; password.autocomplete = "current-password"; password.required = true;
  const error = el("p", "form-error", message); error.hidden = !message;
  const submit = el("button", "btn primary wide", "Sign in securely"); submit.type = "submit";
  const note = el("p", "security-note", "This console never sees provider API keys or chat contents. Your short-lived admin session stays in this tab.");
  form.append(emailLabel, email, passwordLabel, password, error, submit, note);
  form.addEventListener("submit", async (event) => {
    event.preventDefault(); submit.disabled = true; submit.textContent = "Checking access…"; error.hidden = true;
    try { await login(email.value, password.value); renderConsole(); }
    catch (e) { error.textContent = e.message || "Could not sign in."; error.hidden = false; password.value = ""; }
    finally { submit.disabled = false; submit.textContent = "Sign in securely"; }
  });
  card.append(form); page.append(card); app.append(page);
  email.focus();
}
const sections = [
  ["overview", "Overview", "◫"], ["users", "Users", "◎"], ["announcements", "Broadcast", "◉"],
  ["brain", "AI Brain", "✧"], ["plugins", "MCP plugins", "⌘"], ["skills", "Skills", "☆"],
  ["templates", "Image templates", "▧"], ["admins", "Admin access", "♙"], ["activity", "Audit log", "≋"],
];
function renderConsole() {
  app.replaceChildren();
  const shell = el("div", "console-shell");
  const sidebar = el("aside", "sidebar");
  const brand = el("div", "side-brand"); const mark = el("img", "brand-mark"); mark.src = "./maginx.svg"; mark.alt = "";
  const title = el("div", "brand-copy"); title.append(el("strong", "", "Magin X"), el("span", "", "CONTROL ROOM")); brand.append(mark, title);
  sidebar.append(brand);
  const nav = el("nav", "side-nav");
  sections.forEach(([id, label, glyph]) => {
    const item = button("", `nav-item${state.tab === id ? " active" : ""}`, () => { state.tab = id; state.page = 0; renderConsole(); });
    item.append(el("span", "nav-icon", glyph), el("span", "", label)); nav.append(item);
  });
  sidebar.append(nav);
  const sideFoot = el("div", "side-foot"); sideFoot.append(el("span", "online-dot"), el("span", "", "Live account service")); sidebar.append(sideFoot);
  const main = el("main", "main-area");
  const top = el("header", "topbar");
  const heading = el("div", "top-heading"); heading.append(el("span", "eyebrow", "MAGIN X / ADMIN"), el("h1", "", sections.find(([id]) => id === state.tab)?.[1] || "Overview"));
  const user = el("div", "top-actions"); user.append(el("span", "admin-email", state.email || "Admin"), button("Sign out", "btn quiet", clearSession));
  top.append(heading, user); main.append(top);
  const content = el("section", "content"); content.id = "content"; main.append(content);
  shell.append(sidebar, main); app.append(shell);
  loadTab().catch((error) => notify(error.message || "Could not load the console.", true));
}
function setLoading() { const content = document.querySelector("#content"); content.replaceChildren(el("div", "loading-card", "Loading secure data…")); return content; }
function statCard(label, value, detail, accent = "") {
  const card = el("article", `stat-card ${accent}`); card.append(el("span", "stat-label", label), el("strong", "stat-value", String(value)), el("span", "stat-detail", detail)); return card;
}
function dateText(value) {
  if (!value) return "Never";
  const date = new Date(value); return Number.isNaN(date.valueOf()) ? "—" : new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeStyle: "short" }).format(date);
}
async function loadTab() {
  const content = setLoading();
  if (state.tab === "overview") return showOverview(content);
  if (state.tab === "users") return showUsers(content);
  if (state.tab === "announcements") return showAnnouncements(content);
  if (state.tab === "brain") return showBrain(content);
  if (state.tab === "plugins") return showCatalog(content, "plugin");
  if (state.tab === "skills") return showCatalog(content, "skill");
  if (state.tab === "templates") return showCatalog(content, "template");
  if (state.tab === "admins") return showAdmins(content);
  return showActivity(content);
}
async function showOverview(root) {
  const [stats, announcements, events] = await Promise.all([
    rpc("mx_admin_stats"), rpc("mx_admin_announcements"), rpc("mx_admin_audit", { p_limit: 6 }),
  ]);
  if (!root.isConnected) return;
  root.replaceChildren();
  const intro = el("div", "welcome-row");
  const copy = el("div", "welcome-copy"); copy.append(el("p", "eyebrow", "ACCOUNT OPERATIONS"), el("h2", "", "Your remote control room."),
    el("p", "muted", "Manage Magin ID accounts, publish in-app notices, and keep every privileged action accountable."));
  const status = el("div", "service-chip"); status.append(el("span", "online-dot"), el("span", "", "Connected securely")); intro.append(copy, status); root.append(intro);
  const grid = el("div", "stats-grid");
  grid.append(statCard("Online now", stats.online_now, "Valid sessions right now", "blue"),
    statCard("Accounts", stats.total_users, `${stats.enabled_users} enabled`),
    statCard("Live notices", stats.active_announcements, "Visible in the app"));
  root.append(grid);
  const split = el("div", "dashboard-split");
  const panel = el("section", "panel");
  const ph = el("div", "panel-heading"); const panelTitle = el("div"); panelTitle.append(el("h3", "", "Recent announcements"), el("p", "muted", "Published in-app messages")); ph.append(panelTitle, button("Compose", "btn primary", () => { state.tab = "announcements"; renderConsole(); }));
  panel.append(ph);
  if (!announcements.announcements?.length) panel.append(el("div", "empty-state", "No announcements yet. Compose one when you’re ready."));
  else announcements.announcements.slice(0, 4).forEach((item) => panel.append(announcementPreview(item)));
  const auditPanel = el("section", "panel");
  auditPanel.append(el("h3", "", "Security activity"), el("p", "muted", "The latest admin changes"));
  (events.events || []).slice(0, 5).forEach((event) => auditPanel.append(auditRow(event)));
  if (!events.events?.length) auditPanel.append(el("div", "empty-state", "No admin actions recorded yet."));
  split.append(panel, auditPanel); root.append(split);
}
function announcementPreview(item) {
  const card = el("article", "notice-preview");
  const head = el("div", "notice-head"); head.append(el("strong", "", item.title), el("time", "", dateText(item.published_at)));
  card.append(head, el("p", "", item.body)); return card;
}
function auditRow(event) {
  const row = el("div", "audit-row"); const action = event.action.replaceAll("_", " ");
  row.append(el("span", "audit-mark"), el("div", "audit-copy", ""));
  const copy = row.querySelector(".audit-copy"); copy.append(el("strong", "", action), el("span", "muted", `${event.actor || "Admin"}${event.target ? ` → ${event.target}` : ""}`));
  row.append(el("time", "", dateText(event.created_at))); return row;
}
async function showUsers(root) {
  const result = await rpc("mx_admin_users", { p_search: state.search, p_offset: state.page * 50, p_limit: 50 });
  if (!root.isConnected) return;
  root.replaceChildren();
  const toolbar = el("div", "list-toolbar"); const searchBox = el("input", "field search-field"); searchBox.type = "search"; searchBox.placeholder = "Search name or email"; searchBox.value = state.search;
  let searchTimer;
  searchBox.addEventListener("input", () => { clearTimeout(searchTimer); searchTimer = setTimeout(() => { state.search = searchBox.value.trim(); state.page = 0; loadTab(); }, 250); });
  const toolbarTitle = el("div"); toolbarTitle.append(el("h2", "", "Accounts"), el("p", "muted", `${result.total} matching account${result.total === 1 ? "" : "s"}. Online status reflects unexpired sessions.`)); toolbar.append(toolbarTitle, searchBox); root.append(toolbar);
  const tableWrap = el("div", "table-wrap"); const table = el("table", "data-table");
  const thead = el("thead"); const header = el("tr"); ["Account", "Provider", "Last seen", "Status", ""].forEach((label) => header.append(el("th", "", label))); thead.append(header); table.append(thead);
  const tbody = el("tbody");
  (result.users || []).forEach((user) => {
    const tr = el("tr"); const account = el("td", "account-cell"); account.append(el("strong", "", user.name || "Magin user"), el("span", "muted", user.email || "No email"));
    const status = el("td"); const pill = el("span", `pill ${user.disabled ? "danger" : user.online ? "online" : "neutral"}`, user.disabled ? "Suspended" : user.online ? "Online" : "Offline"); status.append(pill);
    tr.append(account, el("td", "", user.provider || "—"), el("td", "", dateText(user.last_seen)), status);
    const actionCell = el("td", "action-cell");
    if (user.disabled) actionCell.append(button("Restore", "btn small", async () => changeUser(user, false)));
    else actionCell.append(button("Suspend", "btn small danger-outline", async () => changeUser(user, true)));
    tr.append(actionCell); tbody.append(tr);
  });
  if (!result.users?.length) { const tr = el("tr"); const td = el("td", "empty-table", "No accounts match this search."); td.colSpan = 5; tr.append(td); tbody.append(tr); }
  table.append(tbody); tableWrap.append(table); root.append(tableWrap);
  const paging = el("div", "pager"); paging.append(el("span", "muted", `Page ${state.page + 1} · ${result.total} accounts`));
  const controls = el("div", "pager-controls"); controls.append(button("Previous", "btn quiet", () => { if (state.page > 0) { state.page--; loadTab(); } }),
    button("Next", "btn quiet", () => { if ((state.page + 1) * 50 < result.total) { state.page++; loadTab(); } })); paging.append(controls); root.append(paging);
}
async function changeUser(user, disabled) {
  const verb = disabled ? "suspend" : "restore";
  if (!confirm(`${verb[0].toUpperCase()}${verb.slice(1)} ${user.email || "this account"}? ${disabled ? "This immediately revokes their active Magin sessions. Their account and data are preserved." : "They will be able to sign in again."}`)) return;
  try { await rpc("mx_admin_set_disabled", { p_sub: user.sub, p_disabled: disabled }); notify(`Account ${disabled ? "suspended" : "restored"}.`); await loadTab(); }
  catch (e) { notify(e.message, true); }
}
async function showAnnouncements(root) {
  const result = await rpc("mx_admin_announcements");
  if (!root.isConnected) return;
  root.replaceChildren();
  const intro = el("div", "list-toolbar"); const introCopy = el("div"); introCopy.append(el("p", "eyebrow", "IN-APP DELIVERY"), el("h2", "", "Announcements"), el("p", "muted", "Published messages appear as a banner and in the app inbox when devices reconnect.")); intro.append(introCopy);
  const compose = button("＋  New announcement", "btn primary", () => openComposer(root)); intro.append(compose); root.append(intro);
  const list = el("div", "notice-list");
  (result.announcements || []).forEach((item) => {
    const card = el("article", `notice-card${item.revoked_at ? " archived" : ""}`);
    const top = el("div", "notice-head"); const noticeTitle = el("div", "notice-title"); noticeTitle.append(el("h3", "", item.title), el("span", `pill ${item.revoked_at ? "neutral" : "online"}`, item.revoked_at ? "Archived" : "Live")); top.append(noticeTitle, el("time", "", dateText(item.published_at)));
    card.append(top, el("p", "notice-body", item.body));
    if (!item.revoked_at) card.append(button("Archive notice", "btn small quiet", async () => {
      if (!confirm(`Archive “${item.title}”? It will disappear from the app on its next refresh.`)) return;
      try { await rpc("mx_admin_archive_announcement", { p_id: item.id }); notify("Announcement archived."); await loadTab(); }
      catch (e) { notify(e.message, true); }
    }));
    list.append(card);
  });
  if (!result.announcements?.length) list.append(el("div", "empty-state panel", "No announcements published. Your first post will show in the app the next time users connect."));
  root.append(list);
}
function openComposer(root) {
  const shade = el("div", "modal-backdrop"); const dialog = el("form", "modal-card");
  dialog.append(el("p", "eyebrow", "SEND TO MAGIN X"), el("h2", "", "Compose announcement"), el("p", "muted", "This is plain text, not email or push. It will appear for all app users when they next connect."));
  const titleLabel = el("label", "field-label", "Title · max 120 characters"); const title = el("input", "field"); title.maxLength = 120; title.required = true;
  const bodyLabel = el("label", "field-label", "Message · max 3,000 characters"); const body = el("textarea", "field textarea"); body.maxLength = 3000; body.required = true; body.rows = 6;
  const actions = el("div", "modal-actions"); actions.append(button("Cancel", "btn quiet", () => shade.remove())); const submit = el("button", "btn primary", "Publish now"); submit.type = "submit"; actions.append(submit);
  dialog.append(titleLabel, title, bodyLabel, body, actions);
  dialog.addEventListener("submit", async (event) => {
    event.preventDefault(); submit.disabled = true; submit.textContent = "Publishing…";
    try { await rpc("mx_admin_publish_announcement", { p_title: title.value, p_body: body.value }); shade.remove(); notify("Announcement published to the in-app feed."); await loadTab(); }
    catch (e) { notify(e.message, true); submit.disabled = false; submit.textContent = "Publish now"; }
  });
  shade.addEventListener("click", (event) => { if (event.target === shade) shade.remove(); }); shade.append(dialog); document.body.append(shade); title.focus();
}
function labelledField(label, value = "", options = {}) {
  const wrap = el("div", "editor-field");
  const caption = el("label", "field-label", label);
  const control = el(options.multiline ? "textarea" : "input", "field" + (options.multiline ? " textarea" : ""));
  if (options.multiline) { control.rows = options.rows || 4; }
  if (options.type) control.type = options.type;
  if (options.required) control.required = true;
  if (options.maxLength) control.maxLength = options.maxLength;
  if (options.placeholder) control.placeholder = options.placeholder;
  control.value = value ?? "";
  wrap.append(caption, control);
  return { wrap, control };
}
function labelledSelect(label, value, choices) {
  const wrap = el("div", "editor-field");
  wrap.append(el("label", "field-label", label));
  const control = el("select", "field");
  choices.forEach(([key, text]) => {
    const option = el("option", "", text); option.value = key; control.append(option);
  });
  control.value = value;
  wrap.append(control);
  return { wrap, control };
}
function labelledToggle(label, checked, description = "") {
  const wrap = el("label", "editor-toggle");
  const box = el("input"); box.type = "checkbox"; box.checked = Boolean(checked);
  const copy = el("span", ""); copy.append(el("strong", "", label));
  if (description) copy.append(el("small", "muted", description));
  wrap.append(box, copy);
  return { wrap, control: box };
}
function editorDialog(kicker, title, subtitle, onSubmit, buildFields) {
  const shade = el("div", "modal-backdrop");
  const dialog = el("form", "modal-card editor-modal");
  dialog.append(el("p", "eyebrow", kicker), el("h2", "", title), el("p", "muted", subtitle));
  const fields = buildFields(dialog);
  const actions = el("div", "modal-actions");
  const cancel = button("Cancel", "btn quiet", () => shade.remove());
  const submit = el("button", "btn primary", "Save and publish"); submit.type = "submit";
  actions.append(cancel, submit); dialog.append(actions);
  dialog.addEventListener("submit", async (event) => {
    event.preventDefault(); submit.disabled = true; submit.textContent = "Saving…";
    try { await onSubmit(fields); shade.remove(); }
    catch (error) { notify(error.message || "Could not save.", true); submit.disabled = false; submit.textContent = "Save and publish"; }
  });
  shade.addEventListener("click", (event) => { if (event.target === shade) shade.remove(); });
  shade.append(dialog); document.body.append(shade);
  dialog.querySelector("input, textarea, select")?.focus();
  return shade;
}
async function showBrain(root) {
  const result = await rpc("mx_admin_brain_list");
  if (!root.isConnected) return;
  root.replaceChildren();
  const toolbar = el("div", "list-toolbar");
  const intro = el("div"); intro.append(el("p", "eyebrow", `SHARED KNOWLEDGE · VERSION ${result.ver ?? "—"}`),
    el("h2", "", "AI Brain"),
    el("p", "muted", "Define what MAGIN X should know and how it should react. Entries publish to the shared Brain catalog; keep private user data out."));
  toolbar.append(intro, button("＋  New Brain entry", "btn primary", () => openBrainEditor())); root.append(toolbar);
  const grid = el("div", "brain-grid");
  (result.entries || []).forEach((entry) => {
    const data = entry.data || {};
    const card = el("article", `brain-card${entry.enabled ? "" : " archived"}`);
    const head = el("div", "notice-head");
    const heading = el("div", "notice-title"); heading.append(el("h3", "", data.name || entry.id), el("span", "pill neutral", entry.kind));
    head.append(heading, el("span", `pill ${entry.enabled ? "online" : "neutral"}`, entry.enabled ? "Enabled" : "Off"));
    card.append(head);
    if (data.knowledge || data.content || data.description) card.append(el("p", "brain-copy", data.knowledge || data.content || data.description));
    if (data.reaction || data.behavior || data.instruction) {
      card.append(el("strong", "brain-label", "How it should react"), el("p", "brain-copy", data.reaction || data.behavior || data.instruction));
    }
    if (data.triggers) card.append(el("p", "muted", `Triggers: ${Array.isArray(data.triggers) ? data.triggers.join(", ") : data.triggers}`));
    const actions = el("div", "card-actions");
    actions.append(button("Edit", "btn small quiet", () => openBrainEditor(entry)));
    actions.append(button("Delete", "btn small danger-outline", async () => {
      if (!confirm(`Delete “${data.name || entry.id}” from the shared AI Brain?`)) return;
      try { await rpc("mx_admin_brain_delete", { p_id: entry.id }); notify("Brain entry deleted."); await loadTab(); }
      catch (error) { notify(error.message, true); }
    }));
    card.append(actions); grid.append(card);
  });
  if (!result.entries?.length) grid.append(el("div", "empty-state panel", "No shared Brain entries yet. Add knowledge, response guidance, and optional triggers to shape how the assistant behaves."));
  root.append(grid);
}
function openBrainEditor(entry = null) {
  const data = entry?.data || {};
  const id = labelledField("Stable ID · lowercase, numbers, - or _", entry?.id || "", { required: true, maxLength: 64, placeholder: "e.g. product-support" });
  const kind = labelledSelect("Entry type", entry?.kind || "lore", [["lore", "Knowledge / lore"], ["rule", "Response rule"], ["person", "Person"], ["group", "Group"]]);
  const name = labelledField("Title", data.name || "", { required: true, maxLength: 180, placeholder: "What should the AI know?" });
  const knowledge = labelledField("What the AI should know", data.knowledge || data.content || data.description || "", { multiline: true, rows: 5, maxLength: 12000, placeholder: "Facts, context, definitions, or domain knowledge…" });
  const reaction = labelledField("How the AI should react", data.reaction || data.behavior || data.instruction || "", { multiline: true, rows: 4, maxLength: 8000, placeholder: "Tone, boundaries, steps, or response rules…" });
  const triggers = labelledField("Optional triggers (comma-separated)", Array.isArray(data.triggers) ? data.triggers.join(", ") : data.triggers || "", { placeholder: "billing, refund, account" });
  const enabled = labelledToggle("Enabled in shared Brain", entry?.enabled ?? true);
  const sort = labelledField("Sort order", String(entry?.sort ?? 100), { type: "number" });
  editorDialog("SHARED AI BEHAVIOR", entry ? "Edit Brain entry" : "Create Brain entry",
    "Keep the guidance clear and factual. Changes publish to the shared Brain version.", async () => {
      const stableId = id.control.value.trim().toLowerCase();
      const old = data;
      const nextData = { ...old, name: name.control.value.trim(), knowledge: knowledge.control.value.trim(), reaction: reaction.control.value.trim(),
        triggers: triggers.control.value.split(",").map((part) => part.trim()).filter(Boolean) };
      const saved = await rpc("mx_admin_brain_put", { p_id: stableId, p_kind: kind.control.value, p_data: nextData,
        p_enabled: enabled.control.checked, p_sort: Number.parseInt(sort.control.value, 10) || 100 });
      notify(`Brain entry published (version ${saved.ver ?? "updated"}).`); await loadTab();
    }, (dialog) => { [id.wrap, kind.wrap, name.wrap, knowledge.wrap, reaction.wrap, triggers.wrap, enabled.wrap, sort.wrap].forEach((node) => dialog.append(node)); return {}; });
}
function slugFromName(name) {
  return name.toLowerCase().normalize("NFKD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9_-]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 48);
}
async function showCatalog(root, kind) {
  const result = await rpc("mx_admin_catalog_list", { p_kind: kind });
  if (!root.isConnected) return;
  root.replaceChildren();
  const label = { plugin: "MCP plugins", skill: "Skills", template: "Image templates" }[kind];
  const blurb = {
    plugin: "Publish a remote MCP connector to the shared catalog. Never paste a real API key here; use per-install placeholders.",
    skill: "Create reusable agent instructions. Enabled shared skills are available to compatible installs after their next catalog sync.",
    template: "Publish reusable image prompt starters for connected MAGIN X installs.",
  }[kind];
  const toolbar = el("div", "list-toolbar"); const copy = el("div");
  copy.append(el("p", "eyebrow", `GLOBAL CATALOG · VERSION ${result.ver ?? "—"}`), el("h2", "", label), el("p", "muted", blurb));
  toolbar.append(copy, button("＋  Create from scratch", "btn primary", () => openCatalogEditor(kind))); root.append(toolbar);
  const tabs = el("div", "catalog-tabs");
  [["plugin", "MCP plugins"], ["skill", "Skills"], ["template", "Image templates"]].forEach(([key, text]) => {
    tabs.append(button(text, `btn small${key === kind ? " primary" : " quiet"}`, () => { state.tab = key === "plugin" ? "plugins" : key === "skill" ? "skills" : "templates"; renderConsole(); }));
  });
  root.append(tabs);
  const items = el("div", "catalog-grid");
  (result.items || []).forEach((item) => {
    const data = item.data || {}; const card = el("article", `catalog-card${item.enabled ? "" : " archived"}`);
    const head = el("div", "notice-head"); const h = el("div", "notice-title"); h.append(el("h3", "", data.name || item.id), el("span", "pill neutral", item.id));
    head.append(h, el("span", `pill ${item.enabled ? "online" : "neutral"}`, item.enabled ? "Published" : "Hidden")); card.append(head);
    if (data.description) card.append(el("p", "muted", data.description));
    if (kind === "plugin") {
      card.append(el("p", "catalog-meta", `${data.transport || "streamable-http"} · ${data.url || "No endpoint"}`));
      if (data.auto_install_all) card.append(el("span", "pill online", "Auto-install enabled"));
    } else if (kind === "skill") {
      card.append(el("p", "catalog-meta", `${data.category || "General"} · ${data.default_on ? "Default on" : "Optional"}`));
      if (data.instruction) card.append(el("p", "catalog-copy", data.instruction));
    } else if (data.prompt) card.append(el("p", "catalog-copy", data.prompt));
    const actions = el("div", "card-actions");
    actions.append(button("Edit", "btn small quiet", () => openCatalogEditor(kind, item)));
    actions.append(button(item.enabled ? "Unpublish" : "Republish", "btn small quiet", async () => {
      try { await rpc("mx_admin_catalog_put", { p_kind: kind, p_id: item.id, p_data: data, p_enabled: !item.enabled, p_sort: item.sort }); notify(`${label} status updated.`); await loadTab(); }
      catch (error) { notify(error.message, true); }
    }));
    actions.append(button("Delete", "btn small danger-outline", async () => {
      if (!confirm(`Remove “${data.name || item.id}” from the global ${label.toLowerCase()} catalog?`)) return;
      try { await rpc("mx_admin_catalog_delete", { p_kind: kind, p_id: item.id }); notify("Catalog item removed."); await loadTab(); }
      catch (error) { notify(error.message, true); }
    }));
    card.append(actions); items.append(card);
  });
  if (!result.items?.length) items.append(el("div", "empty-state panel", `No ${label.toLowerCase()} published yet. Create the first one from scratch.`));
  root.append(items);
}
function openCatalogEditor(kind, item = null) {
  const data = item?.data || {};
  const labels = { plugin: "MCP plugin", skill: "Skill", template: "Image template" };
  const id = labelledField("Stable ID · lowercase, numbers, - or _", item?.id || "", { required: true, maxLength: 48, placeholder: "e.g. docs-helper" });
  const name = labelledField("Name", data.name || "", { required: true, maxLength: 100, placeholder: `New ${labels[kind].toLowerCase()}` });
  name.control.addEventListener("input", () => { if (!item) id.control.value = slugFromName(name.control.value); });
  const description = labelledField("Short description", data.description || "", { multiline: true, rows: 2, maxLength: 700 });
  const enabled = labelledToggle("Publish in global catalog", item?.enabled ?? true);
  const fields = [id.wrap, name.wrap, description.wrap];
  let dataControls = {};
  if (kind === "plugin") {
    const url = labelledField("MCP endpoint URL (HTTPS)", data.url || "", { required: true, placeholder: "https://mcp.example.com/mcp" });
    const transport = labelledSelect("Transport", data.transport || "streamable-http", [["streamable-http", "Streamable HTTP"], ["sse", "Server-Sent Events"]]);
    const headers = labelledField("Header placeholders (JSON object)", JSON.stringify(data.headers || {}, null, 2), { multiline: true, rows: 3, placeholder: '{"Authorization":"Bearer {api_key}"}' });
    const settings = labelledField("Per-user settings (JSON array)", JSON.stringify(data.settings || [], null, 2), { multiline: true, rows: 4, placeholder: '[{"key":"api_key","label":"API key","secret":true,"required":true}]' });
    const autoInstall = labelledToggle("Auto-install for connected agents", data.auto_install_all ?? true,
      "Enabled by default. Compatible agents apply this plugin on their next shared-catalog sync.");
    fields.push(url.wrap, transport.wrap, headers.wrap, settings.wrap, autoInstall.wrap);
    dataControls = { url: url.control, transport: transport.control, headers: headers.control, settings: settings.control, autoInstall: autoInstall.control };
  } else if (kind === "skill") {
    const category = labelledField("Category", data.category || "General", { maxLength: 60 });
    const instruction = labelledField("Skill instructions", data.instruction || "", { multiline: true, rows: 8, required: true, maxLength: 20000, placeholder: "Describe the skill's purpose, trigger, workflow, constraints, and expected output…" });
    const triggers = labelledField("Trigger phrases (one per line)", Array.isArray(data.triggers) ? data.triggers.join("\n") : data.triggers || "", { multiline: true, rows: 3, maxLength: 1000 });
    const defaultOn = labelledToggle("Enable by default on connected agents", data.default_on ?? true,
      "Agents that support shared skills will seed this skill during catalog sync.");
    fields.push(category.wrap, instruction.wrap, triggers.wrap, defaultOn.wrap);
    dataControls = { category: category.control, instruction: instruction.control, triggers: triggers.control, defaultOn: defaultOn.control };
  } else {
    const category = labelledField("Style category", data.category || "Cinematic", { maxLength: 60 });
    const prompt = labelledField("Image prompt", data.prompt || "", { multiline: true, rows: 7, required: true, maxLength: 12000, placeholder: "Describe the image style, composition, and quality…" });
    fields.push(category.wrap, prompt.wrap); dataControls = { category: category.control, prompt: prompt.control };
  }
  fields.push(enabled.wrap);
  editorDialog("GLOBAL CATALOG", item ? `Edit ${labels[kind]}` : `Create ${labels[kind]} from scratch`,
    kind === "plugin" ? "Use placeholders for secrets. The shared catalog never stores user API keys." : "Changes bump the shared catalog version for connected agents.",
    async () => {
      const stableId = id.control.value.trim().toLowerCase();
      const next = { ...data, name: name.control.value.trim(), description: description.control.value.trim() };
      if (kind === "plugin") {
        try { next.headers = JSON.parse(dataControls.headers.value || "{}"); next.settings = JSON.parse(dataControls.settings.value || "[]"); }
        catch { throw new Error("Headers must be a JSON object and settings must be a JSON array."); }
        if (!next.headers || Array.isArray(next.headers) || typeof next.headers !== "object" || !Array.isArray(next.settings)) throw new Error("Check the headers/settings JSON shapes.");
        Object.assign(next, { url: dataControls.url.value.trim(), transport: dataControls.transport.value, auto_install_all: dataControls.autoInstall.checked });
      } else if (kind === "skill") {
        Object.assign(next, { category: dataControls.category.value.trim() || "General", instruction: dataControls.instruction.value.trim(),
          triggers: dataControls.triggers.value.split("\n").map((v) => v.trim()).filter(Boolean), default_on: dataControls.defaultOn.checked });
      } else Object.assign(next, { category: dataControls.category.value.trim() || "Cinematic", prompt: dataControls.prompt.value.trim() });
      const saved = await rpc("mx_admin_catalog_put", { p_kind: kind, p_id: stableId, p_data: next,
        p_enabled: enabled.control.checked, p_sort: item?.sort ?? 100 });
      notify(`${labels[kind]} published (catalog version ${saved.ver ?? "updated"}).`); await loadTab();
    }, (dialog) => { fields.forEach((node) => dialog.append(node)); return {}; });
}

async function showAdmins(root) {
  const result = await rpc("mx_admin_admins");
  if (!root.isConnected) return;
  root.replaceChildren();
  const intro = el("div", "list-toolbar"); const introCopy = el("div"); introCopy.append(el("p", "eyebrow", "PRIVILEGED ACCESS"), el("h2", "", "Admin access"), el("p", "muted", "Only these existing, active Magin ID accounts can use this console. Add another Gmail address as a verified Magin ID account.")); intro.append(introCopy);
  const form = el("form", "add-admin"); const email = el("input", "field"); email.type = "email"; email.required = true; email.placeholder = "another@gmail.com"; email.setAttribute("aria-label", "New admin Magin ID email"); const add = el("button", "btn primary", "Add admin"); add.type = "submit"; form.append(email, add); intro.append(form); root.append(intro);
  form.addEventListener("submit", async (event) => { event.preventDefault(); add.disabled = true; try { await rpc("mx_admin_add_email", { p_email: email.value }); notify("Admin access added."); email.value = ""; await loadTab(); } catch (e) { notify(e.message, true); } finally { add.disabled = false; } });
  const list = el("div", "admin-list panel");
  (result.admins || []).forEach((item) => {
    const row = el("div", "admin-row"); const details = el("div", "", ""); details.append(el("strong", "", item.email), el("span", "muted", `Added ${dateText(item.created_at)}`)); row.append(details);
    if (item.email.toLowerCase() !== state.email.toLowerCase()) row.append(button("Remove", "btn small danger-outline", async () => {
      if (!confirm(`Remove admin access for ${item.email}?`)) return;
      try { await rpc("mx_admin_remove_email", { p_email: item.email }); notify("Admin access removed."); await loadTab(); } catch (e) { notify(e.message, true); }
    })); else row.append(el("span", "pill online", "You"));
    list.append(row);
  }); root.append(list);
}
async function showActivity(root) {
  const result = await rpc("mx_admin_audit", { p_limit: 100 });
  if (!root.isConnected) return;
  const intro = el("div", ""); intro.append(el("p", "eyebrow", "ACCOUNTABILITY"), el("h2", "", "Audit log"), el("p", "muted", "Admin changes only. No passwords, tokens, or conversation content are recorded.")); root.replaceChildren(intro);
  const list = el("div", "audit-list panel");
  (result.events || []).forEach((event) => list.append(auditRow(event)));
  if (!result.events?.length) list.append(el("div", "empty-state", "No administrative changes yet.")); root.append(list);
}

if (state.token) {
  rpc("mx_admin_stats").then(async () => { const me = await rpc("mx_me"); state.email = me.email || "Admin"; renderConsole(); })
    .catch(() => clearSession());
} else renderLogin();
