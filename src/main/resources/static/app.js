const state = {
    gateways: [],
    isBusy: false,
    refreshTimer: null
};

const els = {
    payForm: document.getElementById("payForm"),
    amount: document.getElementById("amount"),
    currency: document.getElementById("currency"),
    gateway: document.getElementById("gateway"),
    customerEmail: document.getElementById("customerEmail"),
    payBtn: document.getElementById("payBtn"),
    paySpinner: document.getElementById("paySpinner"),
    payBtnText: document.getElementById("payBtnText"),
    simulateBtn: document.getElementById("simulateBtn"),
    simSpinner: document.getElementById("simSpinner"),
    simBtnText: document.getElementById("simBtnText"),
    simProgress: document.getElementById("simProgress"),
    resultBox: document.getElementById("resultBox"),
    statTotal: document.getElementById("statTotal"),
    statBreakdown: document.getElementById("statBreakdown"),
    statSuccessRate: document.getElementById("statSuccessRate"),
    statPerGateway: document.getElementById("statPerGateway"),
    filterGateway: document.getElementById("filterGateway"),
    filterStatus: document.getElementById("filterStatus"),
    refreshBtn: document.getElementById("refreshBtn"),
    txTableBody: document.getElementById("txTableBody")
};

function escapeHtml(value) {
    if (value === null || value === undefined) return "";
    return String(value)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function clearValidationErrors() {
    ["amount", "currency", "gateway", "customerEmail"].forEach((field) => {
        const err = document.getElementById(`error-${field}`);
        if (err) err.textContent = "";
        const input = els[field];
        if (input) input.classList.remove("invalid");
    });
}

function showValidationErrors(details) {
    if (!details) return;
    Object.entries(details).forEach(([field, msg]) => {
        const err = document.getElementById(`error-${field}`);
        if (err) err.textContent = msg;
        const input = els[field];
        if (input) input.classList.add("invalid");
    });
}

function showResult(data, isHttpError = false) {
    els.resultBox.classList.remove("hidden", "success", "failed");

    if (isHttpError) {
        els.resultBox.classList.add("failed");
        els.resultBox.innerHTML = `
            <div class="result-title">Request failed</div>
            <div>${escapeHtml(data.error || "Please check the form fields and try again.")}</div>
        `;
        return;
    }

    const ok = data.status === "SUCCESS";
    els.resultBox.classList.add(ok ? "success" : "failed");

    const fallbackHtml = data.fallbackFrom
        ? `<span class="fallback-badge">Fallback used: ${escapeHtml(data.fallbackFrom)} failed &rarr; ${escapeHtml(data.gateway)} succeeded</span>`
        : "";

    const txIdHtml = data.transactionId
        ? `<span>Transaction ID: <code>${escapeHtml(data.transactionId)}</code></span>`
        : `<span>Transaction ID: <code>&mdash;</code></span>`;

    els.resultBox.innerHTML = `
        <div class="result-title">
            <span>${ok ? "Payment Successful" : "Payment Failed"}</span>
            ${fallbackHtml}
        </div>
        <div>${escapeHtml(data.message || "")}</div>
        <div class="result-meta">
            ${txIdHtml}
            <span>Gateway: <strong>${escapeHtml(data.gateway || "N/A")}</strong></span>
            <span>Status: <strong>${escapeHtml(data.status)}</strong></span>
        </div>
    `;
}

function setLoading(isLoading) {
    state.isBusy = isLoading;
    els.payBtn.disabled = isLoading;
    els.simulateBtn.disabled = isLoading;
    els.paySpinner.classList.toggle("hidden", !isLoading);
    els.payBtnText.textContent = isLoading ? "Processing..." : "Pay Now";
}

function setSimulating(isSimulating) {
    state.isBusy = isSimulating;
    els.payBtn.disabled = isSimulating;
    els.simulateBtn.disabled = isSimulating;
    els.simSpinner.classList.toggle("hidden", !isSimulating);
    els.simBtnText.textContent = isSimulating ? "Simulating..." : "Simulate 10 payments";
    els.simProgress.classList.toggle("hidden", !isSimulating);
}

async function loadGateways() {
    try {
        const res = await fetch("/api/gateways");
        if (!res.ok) return;
        const gateways = await res.json();
        state.gateways = gateways;

        els.gateway.innerHTML = `<option value="">AUTO (Smart Routing)</option>`;
        els.filterGateway.innerHTML = `<option value="">All</option>`;
        gateways.forEach((gw) => {
            const opt = document.createElement("option");
            opt.value = gw;
            opt.textContent = gw;
            els.gateway.appendChild(opt);

            const filterOpt = document.createElement("option");
            filterOpt.value = gw;
            filterOpt.textContent = gw;
            els.filterGateway.appendChild(filterOpt);
        });
    } catch (err) {
        console.error("Failed to load gateways:", err);
    }
}

async function loadStats() {
    try {
        const res = await fetch("/api/stats");
        if (!res.ok) return;
        const stats = await res.json();

        els.statTotal.textContent = stats.total ?? 0;
        els.statBreakdown.textContent = `${stats.successCount ?? 0} succeeded · ${stats.failedCount ?? 0} failed`;
        els.statSuccessRate.textContent = `${Number(stats.successRate ?? 0).toFixed(1)}%`;

        const perGateway = stats.perGateway || {};
        const entries = Object.entries(perGateway);
        if (entries.length === 0) {
            els.statPerGateway.innerHTML = `<span class="pill-empty">No gateways registered</span>`;
            return;
        }
        els.statPerGateway.innerHTML = entries
            .map(([gw, count]) => `
                <span class="gw-pill">
                    <span>${escapeHtml(gw)}</span>
                    <span class="count">${escapeHtml(count)}</span>
                </span>
            `)
            .join("");
    } catch (err) {
        console.error("Failed to load stats:", err);
    }
}

function formatTime(isoString) {
    if (!isoString) return "—";
    const date = new Date(isoString);
    if (Number.isNaN(date.getTime())) return isoString;
    return date.toLocaleString(undefined, {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
        second: "2-digit"
    });
}

async function loadTransactions() {
    const params = new URLSearchParams();
    if (els.filterGateway.value) params.set("gateway", els.filterGateway.value);
    if (els.filterStatus.value) params.set("status", els.filterStatus.value);

    const query = params.toString();
    const url = query ? `/api/transactions?${query}` : "/api/transactions";

    try {
        const res = await fetch(url);
        if (!res.ok) return;
        const list = await res.json();

        if (!list.length) {
            els.txTableBody.innerHTML = `
                <tr>
                    <td colspan="8" class="empty-row">No matching transactions found.</td>
                </tr>
            `;
            return;
        }

        els.txTableBody.innerHTML = list.map((tx) => {
            const fallbackCell = tx.fallbackFrom
                ? `<span class="fallback-badge">${escapeHtml(tx.fallbackFrom)} &rarr; ${escapeHtml(tx.gateway)}</span>`
                : `<span class="muted">&mdash;</span>`;
            const txIdCell = tx.transactionId
                ? `<span class="mono">${escapeHtml(tx.transactionId)}</span>`
                : `<span class="muted">&mdash;</span>`;
            const amountFormatted = Number(tx.amount).toFixed(2);

            return `
                <tr>
                    <td class="mono">#${escapeHtml(tx.id)}</td>
                    <td>${escapeHtml(formatTime(tx.createdAt))}</td>
                    <td class="mono">${escapeHtml(amountFormatted)}</td>
                    <td>${escapeHtml(tx.currency)}</td>
                    <td><strong>${escapeHtml(tx.gateway)}</strong></td>
                    <td><span class="status-badge ${escapeHtml(tx.status)}">${escapeHtml(tx.status)}</span></td>
                    <td>${txIdCell}</td>
                    <td>${fallbackCell}</td>
                </tr>
            `;
        }).join("");
    } catch (err) {
        console.error("Failed to load transactions:", err);
    }
}

async function refreshAll() {
    await Promise.all([loadStats(), loadTransactions()]);
}

async function handlePaySubmit(event) {
    event.preventDefault();
    if (state.isBusy) return;

    clearValidationErrors();

    const payload = {
        amount: els.amount.value === "" ? null : Number(els.amount.value),
        currency: els.currency.value,
        customerEmail: els.customerEmail.value.trim()
    };
    if (els.gateway.value) {
        payload.gateway = els.gateway.value;
    }

    setLoading(true);
    try {
        const res = await fetch("/api/pay", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(payload)
        });
        const data = await res.json();

        if (!res.ok) {
            if (data.details) {
                showValidationErrors(data.details);
            }
            showResult(data, true);
        } else {
            showResult(data, false);
            await refreshAll();
        }
    } catch (err) {
        console.error("Payment request failed:", err);
        showResult({ error: "Network error. Is the backend server running?" }, true);
    } finally {
        setLoading(false);
    }
}

async function handleSimulate() {
    if (state.isBusy) return;

    clearValidationErrors();
    setSimulating(true);

    const currencies = ["INR", "USD", "EUR"];
    const gatewayChoices = ["", ...state.gateways];
    const emails = ["alice@example.com", "bob@example.com", "charlie@example.com", "diana@example.com", "evan@example.com"];

    let successCount = 0;
    let fallbackCount = 0;
    let failedCount = 0;
    let lastData = null;

    try {
        for (let i = 1; i <= 10; i++) {
            els.simProgress.textContent = `Running payment ${i} of 10...`;
            const randomAmount = Math.round((Math.random() * 4900 + 100) * 100) / 100;
            const randomCurrency = currencies[Math.floor(Math.random() * currencies.length)];
            const randomGateway = gatewayChoices[Math.floor(Math.random() * gatewayChoices.length)];
            const randomEmail = emails[Math.floor(Math.random() * emails.length)];

            const payload = {
                amount: randomAmount,
                currency: randomCurrency,
                customerEmail: randomEmail
            };
            if (randomGateway) {
                payload.gateway = randomGateway;
            }

            const res = await fetch("/api/pay", {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(payload)
            });
            const data = await res.json();
            lastData = data;

            if (res.ok && data.status === "SUCCESS") {
                successCount++;
                if (data.fallbackFrom) fallbackCount++;
            } else {
                failedCount++;
            }

            await refreshAll();
        }

        if (lastData) {
            els.resultBox.classList.remove("hidden", "success", "failed");
            els.resultBox.classList.add(failedCount === 10 ? "failed" : "success");
            els.resultBox.innerHTML = `
                <div class="result-title">
                    <span>Simulation Complete (10 payments)</span>
                    ${fallbackCount > 0 ? `<span class="fallback-badge">${fallbackCount} fallback${fallbackCount > 1 ? "s" : ""} triggered</span>` : ""}
                </div>
                <div>Succeeded: <strong>${successCount}</strong> &middot; Failed: <strong>${failedCount}</strong> &middot; Fallbacks used: <strong>${fallbackCount}</strong></div>
            `;
        }
    } catch (err) {
        console.error("Simulation failed:", err);
        showResult({ error: "Simulation interrupted due to a network error." }, true);
    } finally {
        setSimulating(false);
        els.simProgress.textContent = "";
    }
}

async function init() {
    els.payForm.addEventListener("submit", handlePaySubmit);
    els.simulateBtn.addEventListener("click", handleSimulate);
    els.filterGateway.addEventListener("change", loadTransactions);
    els.filterStatus.addEventListener("change", loadTransactions);
    els.refreshBtn.addEventListener("click", refreshAll);

    await loadGateways();
    await refreshAll();

    state.refreshTimer = setInterval(refreshAll, 10000);
}

init();
