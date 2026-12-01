const root = document.querySelector("#app");
let user = null,
  csrf = "",
  releases = [],
  selected = null,
  events = [],
  signup = true,
  creating = false,
  adding = false,
  busy = false,
  pending = null;
const h = (value) =>
  String(value ?? "").replace(
    /[&<>"']/g,
    (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[
        c
      ],
  );
const labels = {
  draft: "Draft",
  ready: "Ready",
  released: "Released",
  rolled_back: "Rolled back",
};
async function api(path, body, method) {
  const r = await fetch("/api" + path, {
    method: method || (body === undefined ? "GET" : "POST"),
    headers:
      body === undefined
        ? {}
        : { "Content-Type": "application/json", "X-CSRF-TOKEN": csrf },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  let data;
  try {
    data = await r.json();
  } catch {
    data = { message: "Request failed. Reload and try again." };
  }
  if (!r.ok) throw new Error(data.message || "Request failed.");
  return data;
}
async function session() {
  const s = await api("/session");
  user = s.user;
  csrf = s.csrf;
}
async function refresh() {
  releases = await api("/releases");
}
async function load(id) {
  selected = await api("/releases/" + id);
  events = await api("/releases/" + id + "/events");
  adding = false;
}
function notify(message, error = false) {
  const node = document.createElement("div");
  node.className = "toast" + (error ? " error" : "");
  node.setAttribute("role", error ? "alert" : "status");
  node.textContent = message;
  document.querySelector("#notifications").replaceChildren(node);
  setTimeout(() => node.remove(), 6500);
}
async function task(fn) {
  if (busy) return;
  busy = true;
  root
    .querySelectorAll("button,input,textarea,select")
    .forEach((b) => (b.disabled = true));
  try {
    await fn();
  } catch (error) {
    notify(error.message, true);
  } finally {
    busy = false;
    root
      .querySelectorAll("button,input,textarea,select")
      .forEach((b) => (b.disabled = b.dataset.locked === "true"));
  }
}
const brand = `<a class="brand" href="/"><span class="logo"><i></i><i></i><i></i></span>ReleaseDock</a>`;
const badge = (r) =>
  `<span class="badge ${h(r.state)}"><i></i>${labels[r.state]}</span>`;
const required = (r) => r.items.filter((i) => i.required);
const progress = (r) =>
  `${required(r).filter((i) => i.done).length} / ${required(r).length}`;
function render() {
  if (!user) {
    root.innerHTML = `<main class="entry"><section class="pitch">${brand}<div class="eyebrow">A LITTLE PREPARATION. A CLEARER LAUNCH.</div><h1>Good releases<br>start with <em>clarity.</em></h1><p>Bring your launch checklist, release decisions, and publication history into one thoughtful workspace.</p><div class="sample"><div><span>NEXT RELEASE</span><b>v1.4.0</b></div><h3>Small details. Better launches.</h3><section><i>✓</i> Quality checks completed</section><section><i>✓</i> Documentation reviewed</section><section><i class="unchecked"></i> Release notes ready</section><footer>A CLEAR PATH FROM DRAFT TO RELEASE.</footer></div><div class="pitch-tags"><span>Prepare thoughtfully</span><span>Record clearly</span></div></section><section class="panel auth"><span class="eyebrow">YOUR PERSONAL RELEASE WORKSPACE</span><h2>${signup ? "Make your next launch a little clearer." : "Welcome back."}</h2><p>${signup ? "Create an account and build your first release plan." : "Your next release is waiting for you."}</p><form data-form="auth"><label>Email<input name="email" type="email" autocomplete="email" maxlength="254" required placeholder="you@example.com"></label><label>Password<input name="password" type="password" autocomplete="${signup ? "new-password" : "current-password"}" minlength="10" maxlength="72" required placeholder="At least 10 characters"></label><button class="primary wide">${signup ? "Create account" : "Sign in"}</button></form><button class="text auth-toggle" data-action="toggle-auth">${signup ? "Already have an account? Sign in" : "New here? Create an account"}</button><p class="fine">Private plans. Clear decisions.<br>No deployment connection required.</p></section></main>`;
    return;
  }
  const ready = releases.filter((r) => r.state === "ready").length,
    released = releases.filter((r) => r.state === "released").length;
  root.innerHTML = `<div class="layout"><aside>${brand}<div class="workspace-chip"><span class="avatar">P</span><div>Personal workspace<small>YOUR NEXT LAUNCH STARTS HERE</small></div></div><div class="nav-caption">WORKSPACE</div><button class="nav active" data-action="home"><span>▦</span> My releases <b>${releases.length}</b></button><div class="aside-tip"><span class="dock-mark"><i></i><i></i><i></i></span><strong>Make room for a smoother launch.</strong><p>A clear checklist helps the small details find their place.</p></div><div class="profile"><span class="avatar">${h(user.email[0].toUpperCase())}</span><div><span>${h(user.email)}</span><button class="text" data-action="logout">Sign out</button></div></div></aside><main class="workspace"><header><span>PERSONAL WORKSPACE <b>/</b> ${selected ? "RELEASE PLAN" : "RELEASE OVERVIEW"}</span><span class="header-pill"><i></i> One thoughtful release at a time</span></header>${
    selected
      ? detail()
      : `<section class="page-heading"><div><div class="eyebrow">PREPARE. REVIEW. RECORD.</div><h1>A clear path to<br class="mobile-break"> your next release.</h1><p>Keep the details together. Move forward with a little more clarity.</p></div><button class="primary" data-action="new-release">+ New release</button></section><section class="metrics"><div><span>RELEASE PLANS</span><strong>${releases.length}<small>in your workspace</small></strong></div><div><span>READY TO SHIP</span><strong>${ready}<small>with required checks complete</small></strong></div><div><span>RELEASED</span><strong>${released}<small>publications on record</small></strong></div></section>${creating ? `<form class="panel create-form" data-form="create"><h2>A new release, a clear starting point.</h2><div class="create-grid"><label>Release name<input name="name" required maxlength="100" placeholder="e.g. A better onboarding experience"></label><label>Version<input name="version" required maxlength="30" placeholder="1.4.0"></label></div><label>Summary<textarea name="summary" maxlength="400" placeholder="What is changing in this release?"></textarea></label><div class="form-actions"><button class="text" type="button" data-action="cancel-create">Cancel</button><button class="primary">Create release</button></div></form>` : ""}<section class="section-heading"><h2>Your release plans <span>${releases.length}</span></h2><span>The bigger picture, all in one place</span></section><section class="release-grid">${
          releases.length
            ? releases
                .map(
                  (r) =>
                    `<button class="panel release-card" data-action="open" data-id="${h(r.id)}"><div class="card-top"><span class="version">v${h(r.version)}</span>${badge(r)}</div><h3>${h(r.name)}</h3><p>${h(r.summary || "A new release, ready to take shape.")}</p><div class="readiness"><span>Required checks</span><strong>${progress(r)}</strong></div><div class="mini-checks">${
                      r.items
                        .slice(0, 10)
                        .map((i) => `<i class="${i.done ? "done" : ""}"></i>`)
                        .join("") || "<i></i><i></i><i></i>"
                    }</div><div class="card-footer">Open release <span>→</span></div></button>`,
                )
                .join("")
            : `<div class="panel empty"><span>+</span><h3>Your first release starts here.</h3><p>Create a plan, add the checks that matter, and give your next launch a clear path.</p></div>`
        }</section><section class="guide"><span>01</span><div><h3>Not every detail needs to block a launch.</h3><p>Use required checks for your essentials, and optional checks for the finishing touches.</p></div></section>`
  }<footer class="page-footer"><span>Small details. Thoughtful releases.</span><span>ReleaseDock / 01</span></footer></main></div>`;
}
function detail() {
  const r = selected,
    editable = r.state === "draft";
  const options =
    r.state === "draft"
      ? [["ready", "Mark ready"]]
      : r.state === "ready"
        ? [
            ["released", "Record publication"],
            ["draft", "Return to draft"],
          ]
        : r.state === "released"
          ? [["rolled_back", "Record rollback"]]
          : [];
  return `<button class="text back" data-action="home">← All releases</button><section class="detail-heading"><div><span class="eyebrow">A THOUGHTFUL PLAN, STEP BY STEP</span><h1>${h(r.name)}</h1><p><span class="version">v${h(r.version)}</span> ${h(r.summary)}</p></div>${badge(r)}</section><section class="release-steps">${["draft", "ready", "released", "rolled_back"].map((s, i) => `<div class="${s === r.state ? "current" : ""}"><span>${String(i + 1).padStart(2, "0")}</span><b>${labels[s]}</b></div>`).join("")}</section><div class="detail-grid"><section class="main-column"><section class="panel checklist-panel"><div class="panel-heading"><h2>Release checklist</h2><span>${progress(r)} required</span></div>${r.items.length ? r.items.map((i) => `<article class="check-row"><label class="check-control"><input type="checkbox" data-check="${h(i.id)}" ${i.done ? "checked" : ""} ${editable ? "" : 'disabled data-locked="true"'}><span>${h(i.title)}</span></label><span class="item-tag ${i.required ? "required" : ""}">${i.required ? "Required" : "Optional"}</span>${editable ? `<button class="remove" data-action="remove-item" data-id="${h(i.id)}" aria-label="Remove ${h(i.title)}">×</button>` : ""}</article>`).join("") : `<div class="empty"><span>✓</span><h3>Make the essentials visible.</h3><p>Add the checks you want to complete before this release is ready.</p></div>`}${editable && r.items.length < 20 ? '<button class="add-check" data-action="add-item">+ Add a check</button>' : ""}${!editable ? '<p class="fine">The checklist is fixed at this stage. Ready releases can return to draft for changes.</p>' : ""}</section>${adding ? `<form class="panel item-form" data-form="item"><h2>One more detail, in the right place.</h2><label>Check title<input name="title" required maxlength="100" placeholder="e.g. Release notes reviewed"></label><label class="checkbox"><input type="checkbox" name="required" checked> Required before this release is ready</label><div class="form-actions"><button class="text" type="button" data-action="cancel-item">Cancel</button><button class="primary">Save check</button></div></form>` : ""}<section class="panel history-panel"><div class="panel-heading"><h2>Release history</h2><span>${events.length} records</span></div>${events.map((e) => `<article class="history-item"><i class="${h(e.state)}"></i><div><div><strong>${labels[e.state]}</strong><time>${new Date(e.created).toLocaleString()}</time></div><p>${h(e.note)}</p></div></article>`).join("")}</section></section><div class="side-column"><section class="panel action-panel"><span class="eyebrow">THE NEXT CLEAR STEP</span><h2>${r.state === "draft" ? "Ready for a closer look?" : r.state === "ready" ? "The essentials are in place." : r.state === "released" ? "A publication on record." : "A change, clearly recorded."}</h2><p>${r.state === "draft" ? "Complete the required checks, then mark this release ready." : r.state === "ready" ? "Record the publication when the release has shipped, or return to draft if the plan changes." : r.state === "released" ? "Your release decision is saved. If a rollback happens, add a record to keep the story complete." : "This release is closed. Its checklist and history remain available in your workspace."}</p>${options.length ? `<form data-form="state"><label for="state">Next action</label><select name="state" id="state">${options.map(([value, label]) => `<option value="${value}">${label}</option>`).join("")}</select><label>Change note<textarea name="note" required maxlength="1000" rows="4" placeholder="A little context for this decision."></textarea></label><button class="primary wide">Save release decision</button></form>` : ""}<p class="fine">Records decisions and outcomes.<br>Deployments are managed outside ReleaseDock.</p></section><button class="text reload" data-action="reload">Reload latest version</button><section class="explanation"><span>i</span><h3>Keep the history useful.</h3><p>Each checklist save and state change adds a record. Published and rolled-back plans keep their original checks.</p></section><div class="revision">Saved plan · revision ${r.revision}</div></div></div>`;
}
async function saveItems(items) {
  selected = await api(
    "/releases/" + selected.id + "/checklist",
    { items, revision: selected.revision },
    "PUT",
  );
  events = await api("/releases/" + selected.id + "/events");
  await refresh();
}
root.addEventListener("change", (event) => {
  const id = event.target.dataset.check;
  if (!id || busy) return;
  const previous = selected.items.find((i) => i.id === id).done;
  task(async () => {
    try {
      await saveItems(
        selected.items.map((i) =>
          i.id === id ? { ...i, done: event.target.checked } : i,
        ),
      );
      render();
    } catch (error) {
      event.target.checked = previous;
      throw error;
    }
  });
});
root.addEventListener("submit", (event) => {
  const form = event.target.closest("form");
  if (!form) return;
  event.preventDefault();
  const values = Object.fromEntries(new FormData(form));
  task(async () => {
    switch (form.dataset.form) {
      case "auth":
        await api("/auth/" + (signup ? "signup" : "login"), values);
        await session();
        await refresh();
        render();
        break;
      case "create":
        selected = await api("/releases", values);
        creating = false;
        events = await api("/releases/" + selected.id + "/events");
        await refresh();
        render();
        break;
      case "item":
        await saveItems([
          ...selected.items,
          {
            id: crypto.randomUUID(),
            title: values.title,
            required: values.required === "on",
            done: false,
          },
        ]);
        adding = false;
        render();
        notify("Checklist updated.");
        break;
      case "state": {
        const key = JSON.stringify([
          selected.id,
          selected.revision,
          values.state,
          values.note,
        ]);
        if (pending?.key !== key) pending = { key, id: crypto.randomUUID() };
        selected = await api("/releases/" + selected.id + "/state", {
          state: values.state,
          note: values.note,
          revision: selected.revision,
          requestId: pending.id,
        });
        pending = null;
        events = await api("/releases/" + selected.id + "/events");
        await refresh();
        render();
        notify("Release decision recorded.");
        break;
      }
    }
  });
});
root.addEventListener("click", (event) => {
  const b = event.target.closest("[data-action]");
  if (!b || busy) return;
  task(async () => {
    switch (b.dataset.action) {
      case "toggle-auth":
        signup = !signup;
        render();
        break;
      case "logout":
        await api("/logout", {});
        await session();
        selected = null;
        releases = [];
        render();
        break;
      case "home":
        selected = null;
        creating = false;
        adding = false;
        await refresh();
        render();
        break;
      case "new-release":
        creating = true;
        render();
        document.querySelector("[name=name]").focus();
        break;
      case "cancel-create":
        creating = false;
        render();
        break;
      case "open":
        await load(b.dataset.id);
        render();
        break;
      case "reload":
        await load(selected.id);
        await refresh();
        render();
        break;
      case "add-item":
        adding = true;
        render();
        document.querySelector("[name=title]").focus();
        break;
      case "cancel-item":
        adding = false;
        render();
        break;
      case "remove-item":
        await saveItems(selected.items.filter((i) => i.id !== b.dataset.id));
        render();
        break;
    }
  });
});
await session();
if (user) await refresh();
render();
