const DEFAULT_DAYS = 30;

const DURATION_METRICS = [
	'duration',
	'topLevelDuration',
	'topLevelQueueDuration'
];

const HIDDEN_SERIES_COLOR = '#c6cbd2';

const MAX_VISIBLE_SERIES = 10;

const MILLIS_PER_HOUR = 60 * 60 * 1000;

let barChart = null;
let dates = [];
let rows = [];
let state = null;

function formatDate(date) {
	return date.slice(0, 4) + '-' + date.slice(4, 6) + '-' + date.slice(6, 8);
}

function formatValue(value) {
	if (DURATION_METRICS.includes(state.metric)) {
		return (value / MILLIS_PER_HOUR).toFixed(1) + ' h';
	}

	return value.toLocaleString('en-US', {maximumFractionDigits: 1});
}

function getCategory(jobName) {
	if (jobName.includes('maintenance-') ||
		jobName.includes('mirrors-') ||
		jobName.includes('verification-')) {

		return 'CI Maintenance';
	}

	if (jobName === 'test-portal-acceptance-pullrequest(master)') {
		return 'liferay-portal/master PR\'s';
	}

	if ((jobName === 'test-portal-acceptance-upstream(master)') ||
		(jobName === 'test-portal-acceptance-upstream-dxp(master)') ||
		(jobName === 'test-portal-testsuite-upstream(master)')) {

		return 'liferay-portal/master Upstream';
	}

	if ((jobName === 'test-portal-fixpack-release') ||
		(jobName === 'test-portal-hotfix-release') ||
		(jobName === 'test-portal-release')) {

		return 'Portal Release';
	}

	if (jobName.includes('test-portal-')) {
		return 'liferay-portal-ee PR\'s & Upstream';
	}

	return 'Other';
}

function getDefaultStartDate() {
	return dates[Math.max(dates.length - DEFAULT_DAYS, 0)];
}

function getGroupName(row) {
	if (!state.category) {
		return getCategory(row.jobName);
	}

	if (!state.job) {
		return row.jobName;
	}

	return row[state.groupBy];
}

function getRows() {
	let columnNames = usageData[0];

	return usageData.slice(1).map((values) => {
		let row = {};

		columnNames.forEach((columnName, index) => {
			row[columnName] = values[index];
		});

		return row;
	});
}

function getSelectedDates() {
	return dates.filter(
		(date) => (date >= state.startDate) && (date <= state.endDate));
}

function getSeriesList(selectedDates) {
	let seriesMap = new Map();

	rows.forEach((row) => {
		if ((row.date < selectedDates[0]) ||
			(row.date > selectedDates[selectedDates.length - 1])) {

			return;
		}

		if (state.category &&
			(getCategory(row.jobName) !== state.category)) {

			return;
		}

		if (state.job && (row.jobName !== state.job)) {
			return;
		}

		let name = getGroupName(row);

		if (!seriesMap.has(name)) {
			seriesMap.set(name, {
				name: name,
				total: 0,
				values: selectedDates.map(() => 0)
			});
		}

		let series = seriesMap.get(name);

		let value = row[state.metric];

		series.total += value;
		series.values[selectedDates.indexOf(row.date)] += value;
	});

	let seriesList = Array.from(seriesMap.values());

	seriesList.sort((series1, series2) => series2.total - series1.total);

	if (seriesList.length <= MAX_VISIBLE_SERIES) {
		return seriesList;
	}

	let hiddenSeriesList = seriesList.slice(MAX_VISIBLE_SERIES - 1);

	let total = 0;
	let values = selectedDates.map(() => 0);

	hiddenSeriesList.forEach((series) => {
		total += series.total;

		series.values.forEach((value, index) => {
			values[index] += value;
		});
	});

	seriesList = seriesList.slice(0, MAX_VISIBLE_SERIES - 1);

	seriesList.push({
		hiddenCount: hiddenSeriesList.length,
		name: '+' + hiddenSeriesList.length + ' more',
		total: total,
		values: values
	});

	return seriesList;
}

function getState() {
	let searchParams = new URLSearchParams(window.location.search);

	return {
		category: searchParams.get('category'),
		endDate:
			searchParams.get('endDate') || dates[dates.length - 1],
		groupBy: searchParams.get('groupBy') || 'testSuite',
		job: searchParams.get('job'),
		metric: searchParams.get('metric') || 'duration',
		startDate: searchParams.get('startDate') || getDefaultStartDate()
	};
}

function render() {
	let selectedDates = getSelectedDates();

	if (selectedDates.length === 0) {
		state.endDate = dates[dates.length - 1];
		state.startDate = getDefaultStartDate();

		selectedDates = getSelectedDates();
	}

	let searchParams = new URLSearchParams();

	Object.entries(state).forEach(([key, value]) => {
		if (value) {
			searchParams.set(key, value);
		}
	});

	window.history.replaceState(null, '', '?' + searchParams.toString());

	let seriesList = getSeriesList(selectedDates);

	seriesList.forEach((series, index) => {
		series.color =
			series.hiddenCount ? HIDDEN_SERIES_COLOR : getColor(index);
	});

	renderBreadcrumbs();
	renderChart(selectedDates, seriesList);
	renderControls();
	renderTable(selectedDates, seriesList);
}

function renderBreadcrumbs() {
	let breadcrumbsElement = document.getElementById('usage-breadcrumbs');

	breadcrumbsElement.replaceChildren();

	let breadcrumbs = [
		{name: 'All Categories', stateChanges: {category: null, job: null}}
	];

	if (state.category) {
		breadcrumbs.push({name: state.category, stateChanges: {job: null}});
	}

	if (state.job) {
		breadcrumbs.push({name: state.job, stateChanges: {}});
	}

	breadcrumbs.forEach((breadcrumb, index) => {
		if (index > 0) {
			breadcrumbsElement.append(' › ');
		}

		if (index === (breadcrumbs.length - 1)) {
			let strongElement = document.createElement('strong');

			strongElement.textContent = breadcrumb.name;

			breadcrumbsElement.append(strongElement);

			return;
		}

		let anchorElement = document.createElement('a');

		anchorElement.addEventListener('click', () => {
			Object.assign(state, breadcrumb.stateChanges);

			render();
		});

		anchorElement.textContent = breadcrumb.name;

		breadcrumbsElement.append(anchorElement);
	});
}

function renderChart(selectedDates, seriesList) {
	let metricOptionElement = document.querySelector(
		'#usage-metric option[value="' + state.metric + '"]');

	let chartTitleElement = document.getElementById('usage-chart-title');

	chartTitleElement.textContent =
		metricOptionElement.textContent + ' per Day';

	if (barChart) {
		barChart.destroy();
	}

	barChart = new Chart(document.getElementById('usage-canvas'), {
		data: {
			datasets: seriesList.map((series) => ({
				backgroundColor: series.color,
				data: series.values,
				label: series.name
			})),
			labels: selectedDates.map((date) => formatDate(date))
		},
		options: {
			interaction: {
				mode: 'index'
			},
			maintainAspectRatio: false,
			onClick: (event, elements) => {
				if (elements.length === 0) {
					return;
				}

				let series = seriesList[elements[0].datasetIndex];

				if (!series.hiddenCount) {
					selectGroup(series.name);
				}
			},
			plugins: {
				tooltip: {
					callbacks: {
						footer: (items) => {
							let total = items.reduce(
								(sum, item) => sum + item.raw, 0);

							return 'Total: ' + formatValue(total);
						},
						label: (item) =>
							item.dataset.label + ': ' + formatValue(item.raw)
					},
					filter: (item) => item.raw > 0,
					itemSort: (item1, item2) => item2.raw - item1.raw
				}
			},
			scales: {
				x: {
					stacked: true
				},
				y: {
					stacked: true,
					ticks: {
						callback: (value) => formatValue(value)
					}
				}
			}
		},
		type: 'bar'
	});
}

function renderControls() {
	let endDateElement = document.getElementById('usage-end-date');
	let groupByElement = document.getElementById('usage-group-by');
	let metricElement = document.getElementById('usage-metric');
	let startDateElement = document.getElementById('usage-start-date');

	endDateElement.value = formatDate(state.endDate);
	groupByElement.disabled = !state.job;
	groupByElement.value = state.groupBy;
	metricElement.value = state.metric;
	startDateElement.value = formatDate(state.startDate);

	[endDateElement, startDateElement].forEach((dateElement) => {
		dateElement.max = formatDate(dates[dates.length - 1]);
		dateElement.min = formatDate(dates[0]);
	});
}

function renderTable(selectedDates, seriesList) {
	let groupLabel = 'Category';

	if (state.job) {
		groupLabel =
			(state.groupBy === 'testSuite') ? 'Test Suite' : 'Test Batch Type';
	}
	else if (state.category) {
		groupLabel = 'Job Name';
	}

	let tableTitleElement = document.getElementById('usage-table-title');

	tableTitleElement.textContent =
		groupLabel + ' Totals From ' + formatDate(selectedDates[0]) + ' to ' +
			formatDate(selectedDates[selectedDates.length - 1]);

	let tableElement = document.getElementById('usage-table');

	tableElement.replaceChildren();

	let theadElement = tableElement.createTHead();

	let headerRowElement = theadElement.insertRow();

	[groupLabel, 'Total', 'Per Day', 'Share'].forEach((columnName) => {
		let thElement = document.createElement('th');

		thElement.textContent = columnName;

		headerRowElement.append(thElement);
	});

	let tbodyElement = tableElement.createTBody();

	let grandTotal = seriesList.reduce(
		(sum, series) => sum + series.total, 0);

	seriesList.forEach((series) => {
		let rowElement = tbodyElement.insertRow();

		if (!state.job && !series.hiddenCount) {
			rowElement.classList.add('selectable');

			rowElement.addEventListener(
				'click', () => selectGroup(series.name));
		}

		let share = (grandTotal > 0) ? (100 * series.total / grandTotal) : 0;

		let cellTexts = [
			series.name,
			formatValue(series.total),
			formatValue(series.total / selectedDates.length),
			share.toFixed(1) + '%'
		];

		cellTexts.forEach((cellText) => {
			let cellElement = rowElement.insertCell();

			cellElement.textContent = cellText;
		});
	});
}

function selectGroup(name) {
	if (!state.category) {
		state.category = name;
	}
	else if (!state.job) {
		state.job = name;
	}
	else {
		return;
	}

	render();
}

if ((typeof usageData !== 'undefined') && usageData) {
	rows = getRows();

	dates = Array.from(new Set(rows.map((row) => row.date)));

	dates.sort();

	state = getState();

	document.getElementById('usage-end-date').addEventListener(
		'change',
		(event) => {
			state.endDate = event.target.value.replaceAll('-', '');

			render();
		});

	document.getElementById('usage-group-by').addEventListener(
		'change',
		(event) => {
			state.groupBy = event.target.value;

			render();
		});

	document.getElementById('usage-metric').addEventListener(
		'change',
		(event) => {
			state.metric = event.target.value;

			render();
		});

	document.getElementById('usage-start-date').addEventListener(
		'change',
		(event) => {
			state.startDate = event.target.value.replaceAll('-', '');

			render();
		});

	render();
}