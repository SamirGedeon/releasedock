import { test, expect } from "@playwright/test";
async function register(page: any) {
  const email = "release." + crypto.randomUUID().slice(0, 8) + "@example.com";
  await page.goto("/");
  await page.getByLabel("Email", { exact: true }).fill(email);
  await page
    .getByLabel("Password", { exact: true })
    .fill("a-safe-browser-password");
  await page
    .getByRole("button", { name: "Create account", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: /A clear path to/ }),
  ).toBeVisible();
  return email;
}
async function token(request: any) {
  return (await (await request.get("/api/session")).json()).csrf;
}
async function create(request: any, name: string, version: string) {
  const csrf = await token(request);
  const r = await request.post("/api/releases", {
    headers: { "X-CSRF-TOKEN": csrf },
    data: {
      name,
      version,
      summary: "A thoughtful step toward a better experience.",
    },
  });
  expect(r.status()).toBe(201);
  return r.json();
}
test("prepare release, enforce required checks, record publication and rollback", async ({
  page,
}) => {
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  const email = await register(page);
  await page.getByRole("button", { name: "+ New release" }).click();
  await page.getByLabel("Release name").fill("A better onboarding experience");
  await page.getByLabel("Version", { exact: true }).fill("1.0.0");
  await page
    .getByRole("button", { name: "Create release", exact: true })
    .click();
  await page.getByRole("button", { name: "+ Add a check" }).click();
  await page.getByLabel("Check title").fill("Quality checks completed");
  await page.getByRole("button", { name: "Save check" }).click();
  await page.getByLabel("Change note").fill("Reviewing readiness.");
  await page.getByRole("button", { name: "Save release decision" }).click();
  await expect(page.getByRole("alert")).toContainText("required");
  await page.getByLabel("Quality checks completed", { exact: true }).check();
  await expect(page.locator(".panel-heading").first()).toContainText(
    "1 / 1 required",
  );
  await page.getByLabel("Change note").fill("Required checks have passed.");
  await page.getByRole("button", { name: "Save release decision" }).click();
  await expect(
    page.getByLabel("Quality checks completed", { exact: true }),
  ).toBeDisabled();
  await page
    .getByLabel("Next action", { exact: true })
    .selectOption("released");
  await page.getByLabel("Change note").fill("Version 1.0.0 is now available.");
  await page.getByRole("button", { name: "Save release decision" }).click();
  await expect(page.locator(".detail-heading .badge")).toHaveText("Released");
  await page
    .getByLabel("Change note")
    .fill("Rolled back after a regression was found.");
  await page.getByRole("button", { name: "Save release decision" }).click();
  await expect(page.locator(".detail-heading .badge")).toHaveText(
    "Rolled back",
  );
  await expect(
    page.getByText("Version 1.0.0 is now available.", { exact: true }),
  ).toBeVisible();
  await expect(page.locator(".history-item")).toHaveCount(6);
  await page.reload();
  await page.getByRole("button", { name: /A better onboarding/ }).click();
  await expect(page.locator(".detail-heading .badge")).toHaveText(
    "Rolled back",
  );
  await page.getByRole("button", { name: "Sign out", exact: true }).click();
  await page
    .getByRole("button", { name: "Already have an account? Sign in" })
    .click();
  await page.getByLabel("Email", { exact: true }).fill(email);
  await page
    .getByLabel("Password", { exact: true })
    .fill("a-safe-browser-password");
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(
    page.getByRole("button", { name: /A better onboarding/ }),
  ).toBeVisible();
  expect(errors).toEqual([]);
});
test("real HTTP enforces CSRF, ownership, stale revisions and duplicate decisions", async ({
  page,
  playwright,
}) => {
  await register(page);
  expect(
    (await page.request.post("/api/releases", { data: {} })).status(),
  ).toBe(403);
  let r = await create(page.request, "A clear release", "1.2.3");
  const csrf = await token(page.request);
  const headers = { "X-CSRF-TOKEN": csrf };
  const body = {
    items: [{ id: "qa", title: "Reviewed", required: true, done: true }],
    revision: r.revision,
  };
  r = await (
    await page.request.put(`/api/releases/${r.id}/checklist`, {
      headers,
      data: body,
    })
  ).json();
  expect(
    (
      await page.request.put(`/api/releases/${r.id}/checklist`, {
        headers,
        data: body,
      })
    ).status(),
  ).toBe(409);
  const change = {
    state: "ready",
    note: "Reviewed by the workspace owner.",
    revision: r.revision,
    requestId: crypto.randomUUID(),
  };
  for (let i = 0; i < 2; i++)
    expect(
      (
        await page.request.post(`/api/releases/${r.id}/state`, {
          headers,
          data: change,
        })
      ).ok(),
    ).toBeTruthy();
  expect(
    (await (await page.request.get(`/api/releases/${r.id}/events`)).json())
      .length,
  ).toBe(3);
  const other = await playwright.request.newContext({
    baseURL: "http://localhost:8094",
  });
  let t = await token(other);
  await other.post("/api/auth/signup", {
    headers: { "X-CSRF-TOKEN": t },
    data: {
      email: "other." + crypto.randomUUID().slice(0, 8) + "@example.com",
      password: "a-safe-browser-password",
    },
  });
  expect((await other.get(`/api/releases/${r.id}`)).status()).toBe(404);
  expect((await other.get(`/api/releases/${r.id}/events`)).status()).toBe(404);
  await other.dispose();
});
test("workspace, checklist and mobile screenshots", async ({ page }) => {
  await register(page);
  const csrf = await token(page.request);
  const headers = { "X-CSRF-TOKEN": csrf };
  let release = await create(
    page.request,
    "A better onboarding experience",
    "1.4.0",
  );
  await create(page.request, "Small improvements, everyday", "1.3.1");
  await create(page.request, "A clearer account workspace", "1.5.0");
  const items = [
    { id: "qa", title: "Quality checks completed", required: true, done: true },
    { id: "docs", title: "Documentation reviewed", required: true, done: true },
    { id: "notes", title: "Release notes ready", required: true, done: false },
    {
      id: "polish",
      title: "Final visual polish",
      required: false,
      done: false,
    },
  ];
  await page.request.put(`/api/releases/${release.id}/checklist`, {
    headers,
    data: { items, revision: 1 },
  });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.reload();
  await expect(
    page.getByRole("heading", { name: /A clear path to/ }),
  ).toBeVisible();
  await page.screenshot({ path: "docs/dashboard.png", fullPage: true });
  await page.getByRole("button", { name: /A better onboarding/ }).click();
  await expect(page.locator(".detail-heading h1")).toHaveText(
    "A better onboarding experience",
  );
  await page.screenshot({ path: "docs/checklist.png", fullPage: true });
  await page.setViewportSize({ width: 390, height: 844 });
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
  await page.screenshot({ path: "docs/mobile.png", fullPage: true });
});
