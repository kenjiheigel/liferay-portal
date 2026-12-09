const BUCKET_SERIES_COLOR = '#c6cbd2';

const DEFAULT_DAYS = 30;

const DURATION_METRICS = ['queueTime', 'topLevelDuration', 'totalDuration'];

const MAX_SERIES = 10;

const MILLIS_PER_HOUR = 60 * 60 * 1000;

let dailyChart = null;
let dailyDates = [];
let dailyRows = [];
let state = null;

function drill(name) {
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

function getDailyRows() {
	let columnNames = dailyData[0];

	return dailyData.slice(1).map((values) => {
		let dailyRow = {};

		columnNames.forEach((columnName, index) => {
			dailyRow[columnName] = values[index];
		});

		return dailyRow;
	});
}

function getDates() {
	return dailyDates.filter(
		(date) => (date >= state.startDate) && (date <= state.endDate));
}

function getDefaultStartDate() {
	return dailyDates[Math.max(dailyDates.length - DEFAULT_DAYS, 0)];
}

function getGroupName(dailyRow) {
	if (!state.category) {
		return getCategory(dailyRow.jobName);
	}

	if (!state.job) {
		return dailyRow.jobName;
	}

	return dailyRow[state.groupBy];
}

function getSeriesList(dates) {
	let seriesMap = new Map();

	dailyRows.forEach((dailyRow) => {
		if ((dailyRow.date < dates[0]) ||
			(dailyRow.date > dates[dates.length - 1])) {

			return;
		}

		if (state.category &&
			(getCategory(dailyRow.jobName) !== state.category)) {

			return;
		}

		if (state.job && (dailyRow.jobName !== state.job)) {
			return;
		}

		let name = getGroupName(dailyRow);

		if (!seriesMap.has(name)) {
			seriesMap.set(
				name, {name: name, total: 0, values: dates.map(() => 0)});
		}

		let series = seriesMap.get(name);

		let value = dailyRow[state.metric];

		series.total += value;
		series.values[dates.indexOf(dailyRow.date)] += value;
	});

	let seriesList = Array.from(seriesMap.values());

	seriesList.sort((series1, series2) => series2.total - series1.total);

	if (seriesList.length <= MAX_SERIES) {
		return seriesList;
	}

	let bucketSeriesList = seriesList.slice(MAX_SERIES - 1);

	let bucketSeries = {
		bucket: true,
		name: '(' + bucketSeriesList.length + ' more)',
		total: 0,
		values: dates.map(() => 0)
	};

	bucketSeriesList.forEach((series) => {
		bucketSeries.total += series.total;

		series.values.forEach((value, index) => {
			bucketSeries.values[index] += value;
		});
	});

	seriesList = seriesList.slice(0, MAX_SERIES - 1);

	seriesList.push(bucketSeries);

	return seriesList;
}

function getState() {
	let searchParams = new URLSearchParams(window.location.search);

	return {
		category: searchParams.get('category'),
		endDate:
			searchParams.get('endDate') || dailyDates[dailyDates.length - 1],
		groupBy: searchParams.get('groupBy') || 'testSuite',
		job: searchParams.get('job'),
		metric: searchParams.get('metric') || 'totalDuration',
		startDate: searchParams.get('startDate') || getDefaultStartDate()
	};
}

function render() {
	let dates = getDates();

	if (dates.length === 0) {
		state.endDate = dailyDates[dailyDates.length - 1];
		state.startDate = getDefaultStartDate();

		dates = getDates();
	}

	let searchParams = new URLSearchParams();

	Object.entries(state).forEach(([key, value]) => {
		if (value) {
			searchParams.set(key, value);
		}
	});

	window.history.replaceState(null, '', '?' + searchParams.toString());

	let seriesList = getSeriesList(dates);

	seriesList.forEach((series, index) => {
		series.color = series.bucket ? BUCKET_SERIES_COLOR : getColor(index);
	});

	renderBreadcrumbs();
	renderChart(dates, seriesList);
	renderControls();
	renderTable(dates, seriesList);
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

function renderChart(dates, seriesList) {
	let metricOptionElement = document.querySelector(
		'#usage-metric option:checked');

	let chartTitleElement = document.getElementById('usage-chart-title');

	chartTitleElement.textContent =
		metricOptionElement.textContent + ' per Day';

	if (dailyChart) {
		dailyChart.destroy();
	}

	dailyChart = new Chart(document.getElementById('usage-canvas'), {
		data: {
			datasets: seriesList.map((series) => ({
				backgroundColor: series.color,
				data: series.values,
				label: series.name
			})),
			labels: dates.map((date) => formatDate(date))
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

				if (!series.bucket) {
					drill(series.name);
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
		dateElement.max = formatDate(dailyDates[dailyDates.length - 1]);
		dateElement.min = formatDate(dailyDates[0]);
	});
}

function renderTable(dates, seriesList) {
	let groupName = 'Category';

	if (state.job) {
		groupName =
			(state.groupBy === 'testSuite') ? 'Test Suite' : 'Test Batch Type';
	}
	else if (state.category) {
		groupName = 'Job Name';
	}

	let tableTitleElement = document.getElementById('usage-table-title');

	tableTitleElement.textContent =
		groupName + ' Totals From ' + formatDate(dates[0]) + ' to ' +
			formatDate(dates[dates.length - 1]);

	let tableElement = document.getElementById('usage-table');

	tableElement.replaceChildren();

	let theadElement = tableElement.createTHead();

	let headerRowElement = theadElement.insertRow();

	[groupName, 'Total', 'Per Day', 'Share'].forEach((columnName) => {
		let thElement = document.createElement('th');

		thElement.textContent = columnName;

		headerRowElement.append(thElement);
	});

	let tbodyElement = tableElement.createTBody();

	let grandTotal = seriesList.reduce(
		(sum, series) => sum + series.total, 0);

	seriesList.forEach((series) => {
		let rowElement = tbodyElement.insertRow();

		if (!state.job && !series.bucket) {
			rowElement.classList.add('drillable');

			rowElement.addEventListener('click', () => drill(series.name));
		}

		let share = (grandTotal > 0) ? (100 * series.total / grandTotal) : 0;

		let cellTexts = [
			series.name,
			formatValue(series.total),
			formatValue(series.total / dates.length),
			share.toFixed(1) + '%'
		];

		cellTexts.forEach((cellText) => {
			let cellElement = rowElement.insertCell();

			cellElement.textContent = cellText;
		});
	});
}

if ((typeof dailyData !== 'undefined') && dailyData) {
	dailyRows = getDailyRows();

	dailyDates = Array.from(new Set(dailyRows.map((dailyRow) => dailyRow.date)));

	dailyDates.sort();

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