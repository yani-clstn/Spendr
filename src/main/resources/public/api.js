// Shared by every page. Always resolves, so pages can show data.error instead of failing silently.
async function api(url, method = "GET", body) {
  const options = { method };
  if (body !== undefined) {
    options.headers = { "Content-Type": "application/json" };
    options.body = JSON.stringify(body);
  }

  let res;
  try {
    res = await fetch(url, options);
  } catch (_) {
    return { ok: false, status: 0, data: { error: "Can't reach the server. Check that it is running." } };
  }

  let data = {};
  try {
    data = await res.json();
  } catch (_) {
    // Not JSON: the page shows its own fallback message
  }
  return { ok: res.ok, status: res.status, data };
}
