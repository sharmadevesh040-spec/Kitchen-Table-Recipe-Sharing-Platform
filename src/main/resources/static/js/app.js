document.addEventListener('DOMContentLoaded', () => {
  initStatisticsCharts();
  initActivityStream();
});

function initStatisticsCharts() {
  const root = document.querySelector('[data-stats-url]');
  if (!root) return;

  if (typeof Chart === 'undefined') {
    document.querySelectorAll('.chart-fallback').forEach((el) => { el.hidden = false; });
    return;
  }

  fetch(root.dataset.statsUrl, { headers: { Accept: 'application/json' } })
    .then((res) => (res.ok ? res.json() : Promise.reject(new Error('Stats fetch failed'))))
    .then((data) => {
      renderBar('chart-submissions', data.submissionsPerDay.map((d) => d.date), data.submissionsPerDay.map((d) => d.count), '#B5382A');
      renderBar('chart-comments', data.commentsPerDay.map((d) => d.date), data.commentsPerDay.map((d) => d.count), '#6A635B');
      renderBar('chart-ratings', data.ratingDistribution.map((d) => d.label), data.ratingDistribution.map((d) => d.count), '#8A5E0F');
      renderBar('chart-status', data.recipesByStatus.map((d) => d.label), data.recipesByStatus.map((d) => d.count), ['#8A5E0F', '#3F6B3A', '#7D2424']);
    })
    .catch(() => {
      document.querySelectorAll('.chart-fallback').forEach((el) => { el.hidden = false; });
    });
}

function renderBar(canvasId, labels, values, color) {
  const canvas = document.getElementById(canvasId);
  if (!canvas) return;
  new Chart(canvas, {
    type: 'bar',
    data: {
      labels,
      datasets: [{ data: values, backgroundColor: color, borderRadius: 3 }]
    },
    options: {
      responsive: true,
      plugins: { legend: { display: false } },
      scales: { y: { beginAtZero: true, ticks: { precision: 0 } } }
    }
  });
}

function initActivityStream() {
  const badge = document.getElementById('sse-status');
  const tbody = document.getElementById('activity-tbody');
  if (!badge || !tbody || typeof EventSource === 'undefined') return;

  const setStatus = (text, cls) => {
    badge.textContent = text;
    badge.className = 'badge ' + cls;
  };

  const source = new EventSource(badge.dataset.streamUrl);
  source.addEventListener('open', () => setStatus('Live', 'badge-approved'));
  source.addEventListener('connected', () => setStatus('Live', 'badge-approved'));
  source.addEventListener('error', () => setStatus('Reconnecting', 'badge-pending'));
  source.addEventListener('activity', (event) => {
    const item = JSON.parse(event.data);
    const emptyRow = document.getElementById('activity-empty');
    if (emptyRow) emptyRow.remove();

    const tr = document.createElement('tr');
    const cells = [
      [item.formattedTime || '', 'num'],
      [item.typeLabel || '', ''],
      [item.actorName || '', ''],
      [item.recipeTitle || '-', ''],
      [item.details || '-', '']
    ];
    for (const [text, cls] of cells) {
      const td = document.createElement('td');
      if (cls) td.className = cls;
      td.textContent = text;
      tr.appendChild(td);
    }
    tbody.prepend(tr);
    while (tbody.rows.length > 100) {
      tbody.deleteRow(tbody.rows.length - 1);
    }
  });
}
