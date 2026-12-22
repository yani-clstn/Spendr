// Draws the weekly expense line as SVG, and redraws it when the card changes size.

function svgNode(tag, attributes, text) {
  const node = document.createElementNS("http://www.w3.org/2000/svg", tag);
  for (const [name, value] of Object.entries(attributes)) node.setAttribute(name, value);
  if (text !== undefined) node.textContent = text;
  return node;
}

let chartObserver = null;

function drawWeekChart(container, week) {
  if (chartObserver) chartObserver.disconnect();
  chartObserver = new ResizeObserver(() => paintWeekChart(container, week));
  chartObserver.observe(container);
}

function paintWeekChart(container, week) {
  const width = container.clientWidth;
  const height = 210;
  const top = 42; // room for the amount shown above a point
  const bottom = height - 34;
  const side = 24;
  if (width === 0) return;

  const highest = Math.max(...week.map((day) => day.amount), 1);
  const points = week.map((day, i) => ({
    x: side + (i * (width - side * 2)) / 6,
    y: bottom - (day.amount / highest) * (bottom - top)
  }));
  const line = points.map((p) => `${p.x},${p.y}`).join(" ");

  const svg = svgNode("svg", { viewBox: `0 0 ${width} ${height}`, role: "group", "aria-label": "Spending per day this week" });
  svg.append(
    svgNode("line", { x1: side, x2: width - side, y1: bottom, y2: bottom, stroke: "#c6e2ef" }),
    svgNode("polygon", { points: `${side},${bottom} ${line} ${width - side},${bottom}`, fill: "#219ebc", "fill-opacity": 0.16 }),
    svgNode("polyline", { points: line, fill: "none", stroke: "#219ebc", "stroke-width": 2.5, "stroke-linejoin": "round" })
  );

  const tip = el("div", "chart-tip");
  tip.hidden = true;
  const showTip = (i) => {
    tip.textContent = `${week[i].weekday}: ${formatMoney(week[i].amount)}`;
    tip.hidden = false;
    // Keep the label inside the card at both ends
    const half = tip.offsetWidth / 2;
    tip.style.left = `${Math.min(width - half, Math.max(half, points[i].x))}px`;
    tip.style.top = `${points[i].y - 11}px`;
  };

  week.forEach((day, i) => {
    const column = (width - side * 2) / 6;
    const hit = svgNode("rect", {
      class: "hit", x: points[i].x - column / 2, y: 0, width: column, height, tabindex: 0, role: "img",
      "aria-label": `${day.weekday} ${day.date}: ${formatMoney(day.amount)}`
    });
    hit.addEventListener("pointerenter", () => showTip(i));
    hit.addEventListener("click", () => showTip(i));
    hit.addEventListener("focus", () => showTip(i));
    hit.addEventListener("blur", () => { tip.hidden = true; });
    svg.append(hit, svgNode("circle", { class: "dot", cx: points[i].x, cy: points[i].y, r: 5 }),
      svgNode("text", { x: points[i].x, y: height - 10, "text-anchor": "middle" }, day.weekday));
  });
  svg.addEventListener("pointerleave", () => { tip.hidden = true; });

  container.replaceChildren(svg, tip);
}
