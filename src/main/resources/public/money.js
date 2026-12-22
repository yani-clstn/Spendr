// Shows amounts. Everything is stored in NTD, and conversion happens only here.

const CURRENCIES = {
  NTD: { symbol: "NT$ ", name: "NTD (NT$)" },
  PHP: { symbol: "₱ ", name: "PHP (₱)" },
  USD: { symbol: "$ ", name: "USD ($)" },
  EUR: { symbol: "€ ", name: "EUR (€)" }
};

const money = { main: "NTD", second: null, perNtd: { NTD: 1 }, updatedOn: "" };

async function loadMoney() {
  const res = await api("/api/rates");
  if (!res.ok) return; // amounts stay in NTD
  money.main = res.data.displayCurrency;
  money.perNtd = { NTD: 1, ...res.data.perNtd };
  money.updatedOn = res.data.updatedOn;
  updateRatesNote();
}

function formatIn(currency, ntd) {
  const value = Number(ntd || 0) * money.perNtd[currency];
  const text = Math.abs(value).toLocaleString("en-US", {
    minimumFractionDigits: currency === "NTD" ? 0 : 2,
    maximumFractionDigits: 2
  });
  return (value < 0 ? "-" : "") + CURRENCIES[currency].symbol + text;
}

/** The amount in the main display currency. */
const formatMoney = (ntd) => formatIn(money.main, ntd);

/** The main amount, with the "Convert to" amount beneath it when one is chosen. */
function moneyCell(ntd) {
  const cell = el("span", "", formatMoney(ntd));
  if (money.second && money.second !== money.main) {
    cell.append(el("span", "second-amount", "≈ " + formatIn(money.second, ntd)));
  }
  return cell;
}

/** Replaces {0}, {1} and so on in server text with formatted amounts. */
function fillAmounts(text, amounts) {
  return text.replace(/\{(\d+)\}/g, (_, index) => formatMoney(amounts[index]));
}

/** Pages have an element with id "ratesNote" where converted amounts must be labelled. */
function updateRatesNote() {
  const note = document.getElementById("ratesNote");
  if (!note) return;
  const converted = money.main !== "NTD" || (money.second && money.second !== "NTD");
  note.textContent = converted
    ? `Converted amounts use approximate rates, last updated ${money.updatedOn}. Records are kept in NTD.`
    : "";
}

/** Builds "Select Currency", swap and "Convert to". Calls onChange after each change. */
function drawCurrencyBar(container, onChange) {
  const main = el("select");
  const second = el("select");
  for (const [code, currency] of Object.entries(CURRENCIES)) {
    main.append(new Option(currency.name, code));
    second.append(new Option(currency.name, code));
  }
  main.value = money.main;
  second.value = money.main === "NTD" ? "PHP" : "NTD";

  const apply = () => {
    money.main = main.value;
    money.second = second.value;
    updateRatesNote();
    onChange();
  };
  const swap = iconButton("swap", "Swap currencies", () => {
    [main.value, second.value] = [second.value, main.value];
    apply();
  });
  main.addEventListener("change", apply);
  second.addEventListener("change", apply);
  container.append(el("label", "currency-field", "Select Currency:", main), swap,
    el("label", "currency-field", "Convert to:", second));
  money.second = second.value;
  updateRatesNote();
}
