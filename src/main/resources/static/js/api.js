const API = "/api/v1";

const TOKEN_KEY = "rl_token";
const USER_KEY = "rl_user";

function getToken() {
  return localStorage.getItem(TOKEN_KEY);
}

function getUser() {
  const raw = localStorage.getItem(USER_KEY);
  if (!raw) return null;
  try {
    return JSON.parse(raw);
  } catch {
    return null;
  }
}

function saveSession(authResponse) {
  localStorage.setItem(TOKEN_KEY, authResponse.accessToken);
  localStorage.setItem(USER_KEY, JSON.stringify(authResponse.user));
}

function clearSession() {
  localStorage.removeItem(TOKEN_KEY);
  localStorage.removeItem(USER_KEY);
}

async function api(path, { method = "GET", body } = {}) {
  const headers = { Accept: "application/json" };
  const token = getToken();
  if (token) {
    headers["Authorization"] = "Bearer " + token;
  }
  if (body !== undefined) {
    headers["Content-Type"] = "application/json";
  }

  const res = await fetch(API + path, {
    method,
    headers,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (res.status === 204) {
    return null;
  }

  const text = await res.text();
  let data = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }

  if (!res.ok) {
    let msg = (data && (data.detail || data.title)) || `Request failed (${res.status})`;
    if (data && data.errors && typeof data.errors === "object") {
      const fieldMsgs = Object.entries(data.errors).map(([k, v]) => `${k}: ${v}`);
      if (fieldMsgs.length) {
        msg += " — " + fieldMsgs.join("; ");
      }
    }
    throw new Error(msg);
  }

  return data;
}

function requireRole(expectedRole) {
  const token = getToken();
  const user = getUser();
  if (!token || !user || user.role !== expectedRole) {
    window.location.href = "/index.html";
    return null;
  }
  return user;
}

async function logout() {
  try {
    if (getToken()) {
      await api("/auth/logout", { method: "POST" });
    }
  } catch {
    // ignore errors on logout
  } finally {
    clearSession();
    window.location.href = "/index.html";
  }
}

function showMessage(elementId, text, isError = false) {
  const el = document.getElementById(elementId);
  if (!el) return;
  el.textContent = text;
  el.className = "alert " + (isError ? "alert-error" : "alert-success");
  el.hidden = false;
}

function hideMessage(elementId) {
  const el = document.getElementById(elementId);
  if (!el) return;
  el.hidden = true;
}

function formatMoney(n) {
  const num = Number(n ?? 0);
  return "৳ " + num.toFixed(2);
}

function formatDate(iso) {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return d.toLocaleString(undefined, {
    year: "numeric",
    month: "short",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
  });
}

function escapeHtml(str) {
  return String(str ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#39;");
}
