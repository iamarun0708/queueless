"use strict";
const byId = id => document.getElementById(id);
const [, page, rawKey] = location.pathname.split("/");
const key = encodeURIComponent(decodeURIComponent(rawKey));
const ticketUrl = "/api/tickets/" + key;
const queueUrl = "/api/queues/" + key;
const feedback = message => { byId("feedback").textContent = message; };

async function request(url, options = {}) {
  const response = await fetch(url, { cache: "no-store", ...options });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.error || "Request failed. Refresh and try again.");
  return data;
}

async function change(url, method, input) {
  const csrf = await request("/api/csrf");
  return request(url, {
    method,
    headers: { [csrf.header]: csrf.token, "Content-Type": "application/json" },
    body: input ? JSON.stringify(input) : undefined
  });
}

async function run(button, action) {
  if (button) button.disabled = true;
  feedback("");
  try { await action(); }
  catch (error) { feedback(error.message); }
  finally { if (button && !button.dataset.paused) button.disabled = false; }
}

function venue(name) {
  document.querySelectorAll(".venue").forEach(el => { el.textContent = name; });
}

function showTicket(t) {
  venue(t.queue.name);
  byId("ticket").hidden = false;
  byId("number").textContent = String(t.tokenNumber).padStart(3, "0");
  byId("status").textContent = { WAITING:"Waiting", CANCELLED:"Cancelled", SERVING:"Serving", DONE:"Done", NO_SHOW:"No-show" }[t.status];
  byId("date").textContent = t.tokenDate;
  byId("serving").textContent = t.nowServing ?? "—";
  byId("ahead").textContent = t.status === "WAITING" ? t.peopleAhead : "—";
  byId("leave").hidden = t.status !== "WAITING";
  byId("rejoin").href = "/q/" + encodeURIComponent(t.queue.code);
  byId("rejoin").hidden = t.status !== "CANCELLED";
}

document.querySelector("form").addEventListener("submit", event => {
  event.preventDefault();
  run(byId("get"), async () => {
    const t = await change(queueUrl + "/tickets", "POST", {
      name: byId("name").value.trim(), phone: byId("phone").value.trim()
    });
    location.assign("/t/" + encodeURIComponent(t.ticketKey));
  });
});
const dialog = document.querySelector("dialog");
byId("leave").onclick = () => dialog.showModal();
byId("stay").onclick = () => dialog.close();
byId("confirm").onclick = () => {
  dialog.close();
  run(byId("leave"), async () => showTicket(await change(ticketUrl, "DELETE")));
};
byId("refresh").onclick = () => run(byId("refresh"), async () => showTicket(await request(ticketUrl)));

run(null, async () => {
  if (page === "t") return showTicket(await request(ticketUrl));
  const queue = await request(queueUrl);
  venue(queue.name);
  byId("availability").textContent = queue.status === "OPEN" ? "Open" : "Paused";
  if (queue.status === "PAUSED") {
    byId("get").dataset.paused = "true";
    byId("get").disabled = true;
  }
  byId("join").hidden = false;
});
