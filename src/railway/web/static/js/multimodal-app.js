/**
 * IRCTC Next-Gen Multi-Modal & Vacation Planner Module
 * Powers: 8,990+ Station Autocomplete, 5,186-Train Segment + 1-Interchange Routing,
 * Indian Railways Coach Composition & Berth Maps, Buses, Flights, Metro (8 Cities), Cabs, and Vacation Planner.
 */

let stationAutocompleteTimers = {};
let activeBusSeatsSelection = {};
let activeCoachLayoutState = { trainNumber: '', classCode: 'AC', coachId: 'B1' };
let selectedCoachSeatsMap = {};
let activeFlightSeatState = { flightCode: '', airlineName: '', sourceIata: '', destIata: '', economyFare: 0, businessFare: 0, selected: new Set() };
let activeVacationPlan = null;
let customItinerarySelectedPlaces = new Set();

function showModeSlide(mode, which = 'search') {
    const searchEl = document.getElementById(`${mode}-search-slide`);
    const resultsEl = document.getElementById(`${mode}-results-slide`);
    if (searchEl) searchEl.classList.toggle('hidden', which !== 'search');
    if (resultsEl) {
        resultsEl.classList.toggle('hidden', which !== 'results');
        if (which === 'results') {
            resultsEl.querySelectorAll('.reveal-on-scroll').forEach(el => el.classList.add('is-visible'));
            window.scrollTo({ top: 0, behavior: 'smooth' });
        }
    }
}

let activeBusSeatModalState = { bus: null, selected: new Set() };
let cabLeafletMap = null;
let cabAnimInterval = null;
let lastNetworkDirectTrains = [];

const CAB_ZONES_BY_CITY = {
    Bengaluru: [
        { name: 'KSR Bengaluru Railway Stn (Majestic)', lat: 12.9781, lng: 77.5697 },
        { name: 'Kempegowda International Airport (BLR)', lat: 13.1986, lng: 77.7066 },
        { name: 'MG Road / Brigade Rd', lat: 12.9755, lng: 77.6067 },
        { name: 'Indiranagar (100ft Rd Metro)', lat: 12.9784, lng: 77.6408 },
        { name: 'Koramangala (Sony World / 80ft)', lat: 12.9352, lng: 77.6245 },
        { name: 'Electronic City Phase 1', lat: 12.8452, lng: 77.6602 },
        { name: 'Whitefield (ITPL / Hope Farm)', lat: 12.9876, lng: 77.7381 },
        { name: 'Jayanagar 4th Block', lat: 12.9296, lng: 77.5802 },
        { name: 'Marathahalli Bridge (ORR)', lat: 12.9569, lng: 77.7011 },
        { name: 'Hebbal Flyover', lat: 13.0354, lng: 77.5970 },
        { name: 'Yeshwantpur Junction (YPR)', lat: 13.0238, lng: 77.5504 },
        { name: 'HSR Layout Sector 2', lat: 12.9121, lng: 77.6446 }
    ],
    Delhi: [
        { name: 'New Delhi Railway Station (NDLS)', lat: 28.6429, lng: 77.2191 },
        { name: 'IGI Airport Terminal 3 (DEL)', lat: 28.5562, lng: 77.1000 },
        { name: 'Connaught Place (Rajiv Chowk)', lat: 28.6328, lng: 77.2197 },
        { name: 'Hauz Khas / South Delhi', lat: 28.5494, lng: 77.2001 },
        { name: 'Hazrat Nizamuddin Railway Stn', lat: 28.5889, lng: 77.2536 },
        { name: 'Aerocity / Mahipalpur', lat: 28.5503, lng: 77.1213 },
        { name: 'Noida Sector 18 / Film City', lat: 28.5708, lng: 77.3260 },
        { name: 'Gurugram CyberHub', lat: 28.4950, lng: 77.0895 }
    ],
    Mumbai: [
        { name: 'Chhatrapati Shivaji Maharaj Terminus (CSMT)', lat: 18.9398, lng: 72.8355 },
        { name: 'CSMIA T2 International Airport (BOM)', lat: 19.0896, lng: 72.8656 },
        { name: 'Bandra Kurla Complex (BKC)', lat: 19.0653, lng: 72.8680 },
        { name: 'Dadar West / Plaza', lat: 19.0178, lng: 72.8478 },
        { name: 'Andheri West / Lokhandwala', lat: 19.1363, lng: 72.8277 },
        { name: 'Lower Parel / Worli', lat: 18.9977, lng: 72.8316 },
        { name: 'Powai / Hiranandani', lat: 19.1176, lng: 72.9060 },
        { name: 'Colaba / Gateway of India', lat: 18.9220, lng: 72.8347 }
    ],
    Chennai: [
        { name: 'MGR Chennai Central (MAS)', lat: 13.0827, lng: 80.2750 },
        { name: 'Chennai International Airport (MAA)', lat: 12.9941, lng: 80.1709 },
        { name: 'T. Nagar / Panagal Park', lat: 13.0418, lng: 80.2341 },
        { name: 'OMR / Thoraipakkam IT Corridor', lat: 12.9369, lng: 80.2368 },
        { name: 'Velachery / Guindy', lat: 12.9815, lng: 80.2180 },
        { name: 'Anna Nagar Tower', lat: 13.0850, lng: 80.2101 },
        { name: 'Marina Beach / Mylapore', lat: 13.0500, lng: 80.2824 }
    ],
    Hyderabad: [
        { name: 'Secunderabad Junction (SC)', lat: 17.4344, lng: 78.5013 },
        { name: 'Rajiv Gandhi Airport (HYD)', lat: 17.2403, lng: 78.4294 },
        { name: 'HITEC City / Madhapur', lat: 17.4435, lng: 78.3772 },
        { name: 'Gachibowli Financial District', lat: 17.4401, lng: 78.3489 },
        { name: 'Banjara Hills Road No. 12', lat: 17.4156, lng: 78.4347 },
        { name: 'Charminar / Old City', lat: 17.3616, lng: 78.4747 }
    ],
    Kolkata: [
        { name: 'Howrah Junction (HWH)', lat: 22.5839, lng: 88.3426 },
        { name: 'Netaji Subhas Airport (CCU)', lat: 22.6520, lng: 88.4463 },
        { name: 'Park Street / Esplanade', lat: 22.5551, lng: 88.3516 },
        { name: 'Salt Lake Sector V', lat: 22.5735, lng: 88.4331 },
        { name: 'New Town / Biswa Bangla', lat: 22.5867, lng: 88.4795 }
    ],
    Pune: [
        { name: 'Pune Junction Railway Stn', lat: 18.5289, lng: 73.8744 },
        { name: 'Pune Airport (Lohegaon)', lat: 18.5821, lng: 73.9197 },
        { name: 'Hinjawadi IT Park Phase 1', lat: 18.5913, lng: 73.7389 },
        { name: 'Koregaon Park / KP', lat: 18.5362, lng: 73.8940 },
        { name: 'Kothrud / Deccan Gymkhana', lat: 18.5196, lng: 73.8407 }
    ],
    Goa: [
        { name: 'Madgaon Railway Junction (MAO)', lat: 15.2712, lng: 73.9685 },
        { name: 'Dabolim Airport (GOI)', lat: 15.3808, lng: 73.8314 },
        { name: 'Mopa Manohar Int. Airport (GOX)', lat: 15.7310, lng: 73.8682 },
        { name: 'Calangute / Baga Beach Zone', lat: 15.5494, lng: 73.7535 },
        { name: 'Panaji / Fontainhas Heritage', lat: 15.4909, lng: 73.8278 },
        { name: 'Palolem Beach (South Goa)', lat: 15.0100, lng: 74.0232 }
    ],
    Mysuru: [
        { name: 'Mysuru Junction (MYS)', lat: 12.3137, lng: 76.6435 },
        { name: 'Mysore Palace / KR Circle', lat: 12.3052, lng: 76.6552 },
        { name: 'Chamundi Hill Foothills', lat: 12.2752, lng: 76.6708 },
        { name: 'Hebbal Infosys Campus', lat: 12.3627, lng: 76.5979 }
    ],
    Jaipur: [
        { name: 'Jaipur Junction (JP)', lat: 26.9196, lng: 75.7880 },
        { name: 'Jaipur International Airport (JAI)', lat: 26.8242, lng: 75.8122 },
        { name: 'Hawa Mahal / Pink City', lat: 26.9239, lng: 75.8267 },
        { name: 'Amer Fort Gate', lat: 26.9855, lng: 75.8513 },
        { name: 'Malviya Nagar / GT Central', lat: 26.8549, lng: 75.8243 }
    ]
};

document.addEventListener('DOMContentLoaded', () => {
    const busDate = document.getElementById('bus-date');
    const flightDate = document.getElementById('flight-date');
    const today = new Date().toISOString().split('T')[0];
    if (busDate && !busDate.value) busDate.value = today;
    if (flightDate && !flightDate.value) flightDate.value = today;

    document.addEventListener('click', (e) => {
        if (!e.target.closest('.station-input-wrap')) {
            document.querySelectorAll('.station-autocomplete-list').forEach(el => el.classList.add('hidden'));
        }
    });

    // Populate Bengaluru metro station dropdowns cleanly on Slide 1 without leaving Slide 1
    if (document.getElementById('metro-city-select')) {
        document.getElementById('metro-city-select').value = 'Bengaluru';
        loadMetroStationsUi('Bengaluru', false);
    }
    if (document.getElementById('cab-city-select')) {
        loadCabAreasForCity('Bengaluru');
    }
});

// -------------------------------------------------------------
// 1. 8,990+ STATION AUTOCOMPLETE
// -------------------------------------------------------------
function onStationAutocomplete(field, value) {
    const listId = field === 'source' ? 'source-suggestions' : 'dest-suggestions';
    const box = document.getElementById(listId);
    if (!box) return;

    clearTimeout(stationAutocompleteTimers[field]);
    const q = (value || '').trim();
    if (q.length < 2) {
        box.classList.add('hidden');
        return;
    }

    stationAutocompleteTimers[field] = setTimeout(async () => {
        try {
            const res = await fetch(`/api/stations/search?q=${encodeURIComponent(q)}&limit=10`);
            const json = await res.json();
            if (json.success && Array.isArray(json.data) && json.data.length > 0) {
                box.innerHTML = json.data.map(st => `
                    <div class="station-autocomplete-item" role="option" tabindex="0" onclick="pickAutocompleteStation('${field}', '${st.code}', '${escapeAttr(st.name)}')" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                        <div>
                            <strong>${st.name}</strong> <code style="color:#E9D9CA;">(${st.code})</code>
                            <div style="font-size:10.5px; color:#666;">${st.city}${st.state ? ', ' + st.state : ''} ${st.zone ? '• ' + st.zone : ''}</div>
                        </div>
                        <span style="font-size:10px; color:#0f8a3c; font-weight:700;">${st.haltCount} trains</span>
                    </div>
                `).join('');
                box.classList.remove('hidden');
            } else {
                box.classList.add('hidden');
            }
        } catch (err) {
            box.classList.add('hidden');
        }
    }, 160);
}

function pickAutocompleteStation(field, code, name) {
    const input = document.getElementById(field === 'source' ? 'source-input' : 'dest-input');
    const box = document.getElementById(field === 'source' ? 'source-suggestions' : 'dest-suggestions');
    if (input) input.value = `${name} (${code})`;
    if (box) box.classList.add('hidden');
}

function escapeAttr(s) {
    return String(s || '').replace(/'/g, "\\'").replace(/"/g, '&quot;');
}

function formatDurationHm(mins) {
    const m = Math.max(0, Number(mins) || 0);
    const h = Math.floor(m / 60);
    const rem = m % 60;
    return `${h}h ${String(rem).padStart(2, '0')}m`;
}

// -------------------------------------------------------------
// 2. NETWORK TRAIN SEARCH + INTERCHANGE + MODE COMPARE
// -------------------------------------------------------------
async function searchNetworkTrains(source, dest, preferredClass = 'ALL', trainTypeFilter = 'ALL') {
    const container = document.getElementById('train-results');
    const interContainer = document.getElementById('interchange-results');
    const countPill = document.getElementById('results-count');
    const heading = document.getElementById('results-heading');
    if (!container) return;

    if (heading) heading.textContent = `${source.toUpperCase()} ➔ ${dest.toUpperCase()}`;
    container.innerHTML = `<div class="card" style="padding:28px; text-align:center; color:#555;">Searching 5,186+ Indian Railways trains across 8,990 stations...</div>`;
    if (interContainer) interContainer.innerHTML = '';

    const travelDate = document.getElementById('travel-date')?.value || '';
    const strictDay = document.getElementById('chk-strict-day')?.checked !== false;
    const includeInterchange = document.getElementById('chk-interchange')?.checked !== false;

    loadModeComparisonStrip(source, dest);

    try {
        const url = `/api/trains/network-search?source=${encodeURIComponent(source)}&destination=${encodeURIComponent(dest)}`
            + `&date=${encodeURIComponent(travelDate)}&strictDay=${strictDay}&includeInterchange=${includeInterchange}`;
        const res = await fetch(url);
        const json = await res.json();

        if (!json.success || !json.data) {
            container.innerHTML = `<div class="card" style="padding:24px; color:#c62828;">${json.message || 'Search failed.'}</div>`;
            return;
        }

        let direct = json.data.directTrains || [];
        const interchanges = json.data.interchangeRoutes || [];
        const allDayCount = json.data.allDayDirectCount || 0;

        if (trainTypeFilter && trainTypeFilter !== 'ALL') {
            direct = direct.filter(t => t.trainType === trainTypeFilter);
        }
        if (preferredClass && preferredClass !== 'ALL') {
            const clsCodeMap = { FIRST_AC: '1A', SECOND_AC: '2A', AC: '3A', THIRD_ECONOMY: '3E', SLEEPER: 'SL', CHAIR_CAR: 'CC', EXECUTIVE_CHAIR_CAR: 'EC', GENERAL: '2S' };
            const wanted = clsCodeMap[preferredClass] || preferredClass;
            direct = direct.filter(t => (t.classesCsv || '').includes(wanted));
        }

        allDemoTrains = direct.map(d => ({
            number: d.number,
            name: d.name,
            source: d.sourceName,
            destination: d.destName,
            departureTime: d.departure24h,
            arrivalTime: d.arrival24h,
            availableSeats: d.availableSeats,
            totalSeats: d.totalSeats,
            occupancyPercent: d.occupancyPercent,
            baseFare: d.baseFare,
            trainType: d.trainType
        }));

        if (countPill) {
            countPill.textContent = `${direct.length} Direct • ${interchanges.length} Interchange`;
            countPill.className = `avail-status-pill ${direct.length > 0 ? 'available' : 'waiting'}`;
        }

        if (direct.length === 0) {
            lastNetworkDirectTrains = [];
            const hint = (strictDay && allDayCount > 0)
                ? `<p style="margin-top:8px; color:#e65100;"><strong>${allDayCount} direct train(s)</strong> run on other days of the week. Uncheck <em>Strict Running Day</em> to view all-day schedules.</p>`
                : '';
            container.innerHTML = `
                <div class="card" style="padding:24px; text-align:center;">
                    <h4 style="color:#E9D9CA; margin-bottom:6px;">No Direct Trains Found for ${source} ➔ ${dest}</h4>
                    <p style="font-size:13px; color:#666;">Showing alternate connecting (interchange) train routes below, or explore Flights / Buses / Vacation Planner.</p>
                    ${hint}
                </div>
            `;
        } else {
            lastNetworkDirectTrains = direct.slice();
            const sortMode = document.getElementById('train-sort-select')?.value || 'DEFAULT';
            renderSortedNetworkTrains(container, lastNetworkDirectTrains, sortMode);
        }

        if (interContainer) {
            renderInterchangeRoutes(interContainer, interchanges, source, dest);
        }
    } catch (err) {
        container.innerHTML = `<div class="card" style="padding:24px; color:#c62828;">Network search error: ${err.message}</div>`;
    }
}

function renderSortedNetworkTrains(container, trains, sortMode = 'DEFAULT') {
    const sorted = trains.slice();
    if (sortMode === 'FARE_ASC') {
        sorted.sort((a, b) => (Number(a.baseFare) || 0) - (Number(b.baseFare) || 0));
    } else if (sortMode === 'DEP_ASC') {
        sorted.sort((a, b) => String(a.departure24h || '').localeCompare(String(b.departure24h || '')));
    } else if (sortMode === 'SEATS_DESC') {
        sorted.sort((a, b) => (Number(b.availableSeats) || 0) - (Number(a.availableSeats) || 0));
    }
    container.innerHTML = '';
    sorted.slice(0, 30).forEach(d => {
        container.appendChild(createNetworkTrainCard(d));
    });
    if (sorted.length > 30) {
        const moreNote = document.createElement('div');
        moreNote.style.cssText = 'text-align:center; padding:10px; font-size:12px; color:#555;';
        moreNote.textContent = `Showing top 30 of ${sorted.length} matching direct trains.`;
        container.appendChild(moreNote);
    }
}

function sortRenderedTrainResults(sortMode) {
    const container = document.getElementById('train-results');
    if (!container || !lastNetworkDirectTrains || lastNetworkDirectTrains.length === 0) return;
    renderSortedNetworkTrains(container, lastNetworkDirectTrains, sortMode);
}

function createNetworkTrainCard(t) {
    const card = document.createElement('div');
    card.className = 'irctc-train-card';
    card.id = `train-card-${t.number}`;

    const isAvail = t.availableSeats > 0;
    const availClass = isAvail ? 'available' : 'waiting';
    const availLabel = isAvail ? `AVL-${String(t.availableSeats).padStart(3, '0')}` : 'WL ACTIVE';
    const classes = (t.classesCsv || '2S,SL,3A').split(',').filter(Boolean);
    const multMap = { '2S': 1.0, 'SL': 1.5, '3E': 2.2, '3A': 2.5, '2A': 3.4, '1A': 4.8, 'CC': 1.8, 'EC': 3.2 };
    const enumMap = { '2S': 'GENERAL', 'SL': 'SLEEPER', '3E': 'THIRD_ECONOMY', '3A': 'AC', '2A': 'SECOND_AC', '1A': 'FIRST_AC', 'CC': 'CHAIR_CAR', 'EC': 'EXECUTIVE_CHAIR_CAR' };

    const classCardsHtml = classes.map((code, idx) => {
        const mult = multMap[code] || 1.5;
        const estFare = Math.round(t.baseFare * mult);
        const clsEnum = enumMap[code] || 'GENERAL';
        return `
            <div class="class-card ${idx === 0 ? 'selected' : ''}" onclick="selectClassCard('${t.number}', '${clsEnum}', this)">
                <div class="class-top-meta">
                    <span class="class-code">${code}</span>
                    <span class="class-fare">₹${estFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}">${availLabel}</div>
            </div>
        `;
    }).join('');

    const defaultClassEnum = enumMap[classes[0]] || 'GENERAL';
    const occPct = typeof t.occupancyPercent === 'number' ? t.occupancyPercent : 0;
    const mask = (t.runningDays && t.runningDays.length === 7) ? t.runningDays : '1111111';
    const dayLetters = ['M', 'T', 'W', 'T', 'F', 'S', 'S'];
    const daysHtml = dayLetters.map((dl, idx) =>
        `<span class="day ${mask[idx] === '1' ? 'active' : ''}">${dl}</span>`
    ).join('');

    card.innerHTML = `
        <div class="train-header-row">
            <div class="train-title-area">
                <span class="train-name-tag">${t.number} | ${t.name.toUpperCase()}</span>
                <span class="train-type-badge ${t.trainType === 'VANDE_BHARAT' ? 'vb' : ''}">${t.rawType || t.trainType}</span>
                <span class="occupancy-pill ${occPct >= 80 ? 'high' : ''}">${occPct}% Occupied</span>
            </div>
            <div class="runs-on-days">
                <span>Runs On:</span>
                ${daysHtml}
                <span style="margin-left:6px; font-size:11px; color:#555;">(${t.zone || 'IR'})</span>
            </div>
        </div>

        <div class="train-schedule-row">
            <div class="sched-col">
                <span class="time-val">${t.departure24h}</span>
                <span class="station-val">${t.sourceName.toUpperCase()} (${t.sourceCode})</span>
            </div>
            <div class="sched-col center">
                <span class="duration-line">⏱️ ${formatDurationHm(t.durationMinutes)} &bull; ${t.distanceKm} km</span>
                <div class="track-line"></div>
                <span style="font-size:11px; color:#666;">24h IRCTC Timetable</span>
            </div>
            <div class="sched-col right">
                <span class="time-val">${t.arrival24h}</span>
                <span class="station-val">${t.destName.toUpperCase()} (${t.destCode})</span>
            </div>
        </div>

        <div class="class-boxes-row">
            ${classCardsHtml}
            <div class="card-actions-row" style="flex-wrap:wrap; gap:6px;">
                <button type="button" class="btn-book-class" onclick="openBookingModal('${t.number}', '${defaultClassEnum}')">Book Now ↗</button>
                <button type="button" class="btn-card-schedule" onclick="openCoachLayoutModal('${t.number}', '${classes[0] || '3A'}')">🎟️ Select Seats</button>
                <button type="button" class="btn-card-schedule" onclick="openScheduleModal('${t.number}')">🗺️ Route &amp; Live</button>
                <button type="button" class="btn-card-schedule" style="color:#6ee7b7; border-color:rgba(52,211,153,0.35);" onclick="openVacationForDestination('${escapeAttr(t.sourceName)}', '${escapeAttr(t.destName)}')">🌴 Plan Trip</button>
            </div>
        </div>
    `;
    return card;
}

function renderInterchangeRoutes(container, routes, src, dst) {
    if (!routes || routes.length === 0) {
        container.innerHTML = '';
        return;
    }
    let html = `
        <div class="glass-alert amber" style="margin-bottom:12px;">
            <strong style="font-size:14px;">🔁 Alternate Connecting / Interchange Train Routes (${routes.length} found)</strong>
            <div style="font-size:12px; opacity:0.9; margin-top:3px;">Clear boarding station, deboarding junction, layover time, and connecting train schedule from ${src} to ${dst}.</div>
        </div>
    `;
    routes.forEach((r, idx) => {
        const transferNote = r.sameCityTransfer
            ? `<div style="color:#fca5a5; font-size:10.5px; margin-top:4px;">🚕 Same-City Station Transfer (${r.deboardCode} ➔ ${r.reboardCode}, ~${r.transferDistanceKm} km)</div>`
            : `<div style="color:#6ee7b7; font-size:10.5px; margin-top:4px;">🚶 Same Junction Platform Change (${r.deboardCode})</div>`;

        html += `
            <div class="interchange-card">
                <div style="display:flex; justify-content:space-between; flex-wrap:wrap; gap:8px; align-items:center;">
                    <div>
                        <strong style="color:#fff;">Option #${idx + 1}: 1-Interchange Connecting Journey</strong>
                        <span class="occupancy-pill" style="margin-left:8px;">Total: ${formatDurationHm(r.totalDurationMinutes)} • ${r.totalDistanceKm} km</span>
                    </div>
                    <div style="font-weight:800; color:#fcd34d;">Combined Base Fare: ₹${r.totalBaseFare.toFixed(0)}</div>
                </div>
                <div class="interchange-steps">
                    <div class="interchange-leg-box">
                        <div style="font-weight:800; color:#E9D9CA;">1️⃣ BOARD: ${r.leg1TrainNumber} • ${r.leg1TrainName}</div>
                        <div style="margin-top:4px;"><strong>Board at:</strong> ${r.boardName} (${r.boardCode}) at <code>${r.boardDep24h}</code></div>
                        <div><strong>Deboard at:</strong> ${r.deboardName} (${r.deboardCode}) at <code>${r.deboardArr24h}</code></div>
                        <div style="margin-top:4px; color:#6ee7b7; font-weight:700;">Duration: ${formatDurationHm(r.leg1DurationMinutes)} • ${r.leg1DistanceKm} km • Seats: ${r.leg1AvailableSeats}</div>
                    </div>
                    <div class="interchange-hub-badge">
                        ⏳ LAYOVER<br>${formatDurationHm(r.layoverMinutes)}
                        ${transferNote}
                    </div>
                    <div class="interchange-leg-box">
                        <div style="font-weight:800; color:#E9D9CA;">2️⃣ CONNECTING: ${r.leg2TrainNumber} • ${r.leg2TrainName}</div>
                        <div style="margin-top:4px;"><strong>Board at:</strong> ${r.reboardName} (${r.reboardCode}) at <code>${r.reboardDep24h}</code></div>
                        <div><strong>Arrive at:</strong> ${r.arriveName} (${r.arriveCode}) at <code>${r.arriveArr24h}</code></div>
                        <div style="margin-top:4px; color:#6ee7b7; font-weight:700;">Duration: ${formatDurationHm(r.leg2DurationMinutes)} • ${r.leg2DistanceKm} km • Seats: ${r.leg2AvailableSeats}</div>
                    </div>
                </div>
                <div style="display:flex; flex-wrap:wrap; gap:8px; justify-content:flex-end;">
                    <button type="button" class="btn-card-schedule" onclick="openScheduleModal('${r.leg1TrainNumber}')">Leg 1 Schedule</button>
                    <button type="button" class="btn-card-schedule" onclick="openScheduleModal('${r.leg2TrainNumber}')">Leg 2 Schedule</button>
                    <button type="button" class="btn-book-class" onclick="bookInterchangeJourney('${r.leg1TrainNumber}', '${r.leg2TrainNumber}', '${r.boardCode}', '${r.deboardCode}', '${r.arriveCode}')">Book Connecting Journey (2 PNRs) ➔</button>
                </div>
            </div>
        `;
    });
    container.innerHTML = html;
}

async function bookInterchangeJourney(t1, t2, boardCode, hubCode, arriveCode) {
    const name = prompt(`Enter Passenger Full Name for Connecting Journey (${t1} ➔ ${hubCode} ➔ ${t2}):`, 'Aarav Sharma');
    if (!name || !name.trim()) return;
    const ageStr = prompt('Enter Passenger Age:', '32');
    const age = Math.max(1, Math.min(110, parseInt(ageStr || '32', 10) || 32));

    try {
        const r1 = await fetch('/api/bookings', {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ trainNumber: t1, passengerName: name.trim(), passengerAge: age, seatCount: 1, ticketClass: 'GENERAL', quota: 'GENERAL' })
        });
        const j1 = await r1.json();
        const r2 = await fetch('/api/bookings', {
            method: 'POST', headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ trainNumber: t2, passengerName: name.trim(), passengerAge: age, seatCount: 1, ticketClass: 'GENERAL', quota: 'GENERAL' })
        });
        const j2 = await r2.json();
        if (j1.success && j2.success) {
            showToast(`✅ Connecting Journey Confirmed! Leg 1: ${j1.data.pnr} | Leg 2: ${j2.data.pnr}`, 'success');
            displayErsTicket(j1.data);
        } else {
            showToast(`Booking issue: ${j1.message || ''} ${j2.message || ''}`, 'error');
        }
    } catch (err) {
        showToast('Error booking connecting journey: ' + err.message, 'error');
    }
}

async function loadModeComparisonStrip(source, dest) {
    const strip = document.getElementById('mode-compare-strip');
    if (!strip) return;
    try {
        const res = await fetch(`/api/multimodal/compare?source=${encodeURIComponent(source)}&destination=${encodeURIComponent(dest)}`);
        const json = await res.json();
        if (!json.success || !json.data) return;
        const d = json.data;
        strip.classList.remove('hidden');
        strip.innerHTML = `
            <div class="mode-compare-card" onclick="switchTab('search-tab')">
                <div style="font-size:11px; color:var(--text-muted); font-weight:700;">🚆 TRAINS</div>
                <div style="font-size:14px; font-weight:800; color:#fff;">${d.directTrainCount} Direct / ${d.interchangeCount} Alt</div>
                <div style="font-size:11px; color:#6ee7b7;">${d.bestDirectTrain ? 'From ₹' + Math.round(d.bestDirectTrain.baseFare) : (d.bestInterchange ? 'Alt from ₹' + Math.round(d.bestInterchange.totalBaseFare) : 'Check timetable')}</div>
            </div>
            <div class="mode-compare-card" onclick="switchTab('flights-tab'); quickSearchFlight('${escapeAttr(source)}','${escapeAttr(dest)}');">
                <div style="font-size:11px; color:var(--text-muted); font-weight:700;">✈️ FLIGHTS</div>
                <div style="font-size:14px; font-weight:800; color:#fff;">${d.flightCount} Flight(s)</div>
                <div style="font-size:11px; color:#6ee7b7;">${d.bestFlight ? 'From ₹' + Math.round(d.bestFlight.economyFare) + ' (' + formatDurationHm(d.bestFlight.durationMinutes) + ')' : 'Search airport hubs'}</div>
            </div>
            <div class="mode-compare-card" onclick="switchTab('buses-tab'); quickSearchBus('${escapeAttr(source)}','${escapeAttr(dest)}');">
                <div style="font-size:11px; color:var(--text-muted); font-weight:700;">🚌 BUSES</div>
                <div style="font-size:14px; font-weight:800; color:#fff;">${d.busCount} Coach(es)</div>
                <div style="font-size:11px; color:#6ee7b7;">${d.bestBus ? 'From ₹' + Math.round(d.bestBus.fare) + ' (' + d.bestBus.busType + ')' : 'Check highway buses'}</div>
            </div>
            <div class="mode-compare-card" onclick="openCabForCity('${escapeAttr(dest)}'); switchTab('cabs-tab');">
                <div style="font-size:11px; color:var(--text-muted); font-weight:700;">🚕 CAB</div>
                <div style="font-size:14px; font-weight:800; color:#fff;">Area Pickup Zones</div>
                <div style="font-size:11px; color:#6ee7b7;">Select City Areas &amp; Uber Map ↗</div>
            </div>
            <div class="mode-compare-card" style="background:rgba(16,185,129,0.12); border-color:rgba(52,211,153,0.35);" onclick="openVacationForDestination('${escapeAttr(source)}','${escapeAttr(dest)}')">
                <div style="font-size:11px; color:#6ee7b7; font-weight:700;">🌴 VACATION PLANNER</div>
                <div style="font-size:14px; font-weight:800; color:#fff;">Rooms &amp; Places in ${dest}</div>
                <div style="font-size:11px; color:#a7f3d0;">Auto Itinerary &amp; Budget ↗</div>
            </div>
        `;
    } catch (ignored) {}
}

// -------------------------------------------------------------
// 3. INTERACTIVE MOVIE-STYLE TRAIN COACH & SEAT PICKER
// -------------------------------------------------------------
async function openCoachLayoutModal(trainNumber, preferredClassCode = '') {
    const modal = document.getElementById('coach-layout-modal');
    if (!modal) return;
    activeCoachLayoutState.trainNumber = trainNumber;
    if (!selectedCoachSeatsMap[trainNumber]) {
        selectedCoachSeatsMap[trainNumber] = new Set();
    }
    updateSelectedCoachSeatsSummary(trainNumber);
    document.getElementById('coach-layout-title').textContent = `${trainNumber} — SELECT SPECIFIC BERTHS / SEATS`;
    document.getElementById('coach-bay-grid').innerHTML = '<div style="padding:20px;">Loading coach rake &amp; berth layout...</div>';
    modal.classList.remove('hidden');

    try {
        const res = await fetch(`/api/trains/${encodeURIComponent(trainNumber)}/coaches`);
        const json = await res.json();
        if (json.success && json.data) {
            document.getElementById('coach-rake-strip').textContent = `RAKE COMPOSITION: ${json.data.coachComposition}`;
            const coaches = json.data.coaches || [];
            let initialIdx = 0;
            if (preferredClassCode) {
                const matchIdx = coaches.findIndex(c => c.classCode === preferredClassCode);
                if (matchIdx >= 0) initialIdx = matchIdx;
            }
            const pills = document.getElementById('coach-selector-pills');
            pills.innerHTML = coaches.map((c, idx) => `
                <button type="button" class="chip-btn ${idx === initialIdx ? 'active' : ''}"
                    onclick="loadCoachSeatGrid('${trainNumber}', '${c.coachId}', '${c.classCode}', this, false)">
                    ${c.coachId} (${c.classCode})
                </button>
            `).join('') + `
                <button type="button" class="chip-btn"
                    onclick="loadCoachSeatGrid('${trainNumber}', 'GS', '2S', this, true)"
                    title="General Unreserved Coach — Open Seating (Cannot Reserve Specific Seat)">
                    GS (General Unreserved 🚫)
                </button>
            `;
            if (coaches.length > 0) {
                const chosen = coaches[initialIdx];
                loadCoachSeatGrid(trainNumber, chosen.coachId, chosen.classCode, pills.querySelectorAll('button')[initialIdx], false);
            }
        }
    } catch (err) {
        document.getElementById('coach-bay-grid').innerHTML = `<div style="color:#fca5a5;">Unable to load coach map: ${err.message}</div>`;
    }
}

function toggleCoachSeat(trainNumber, seatLabel, btn, bayNumber, seatNumber) {
    if (activeCoachLayoutState.isUnreserved) {
        showToast('Unreserved General Coach (GS): Open walk-in seating — individual seats cannot be reserved.', 'error');
        return;
    }
    if (!selectedCoachSeatsMap[trainNumber]) {
        selectedCoachSeatsMap[trainNumber] = new Set();
    }
    const set = selectedCoachSeatsMap[trainNumber];
    if (set.has(seatLabel)) {
        set.delete(seatLabel);
        if (btn) btn.classList.remove('selected-seat');
    } else {
        if (set.size >= 6) {
            showToast('Maximum 6 seats per passenger booking.', 'error');
            return;
        }
        set.add(seatLabel);
        if (btn) btn.classList.add('selected-seat');
    }
    if (bayNumber && typeof focusCoach3dOnBay === 'function') {
        focusCoach3dOnBay(bayNumber, seatNumber);
    }
    if (typeof refreshCoach3dSelectionColors === 'function') {
        refreshCoach3dSelectionColors(set);
    }
    updateSelectedCoachSeatsSummary(trainNumber);
}

function clearSelectedCoachSeats() {
    const tn = activeCoachLayoutState.trainNumber;
    if (tn && selectedCoachSeatsMap[tn]) {
        selectedCoachSeatsMap[tn].clear();
    }
    document.querySelectorAll('#coach-bay-grid .coach-berth-pill.selected-seat').forEach(el => el.classList.remove('selected-seat'));
    if (typeof refreshCoach3dSelectionColors === 'function') {
        refreshCoach3dSelectionColors(new Set());
    }
    if (tn) updateSelectedCoachSeatsSummary(tn);
}

function updateSelectedCoachSeatsSummary(trainNumber) {
    const el = document.getElementById('coach-selected-summary');
    const bookBtn = document.getElementById('coach-layout-book-btn');
    const set = selectedCoachSeatsMap[trainNumber] || new Set();
    const list = Array.from(set);
    if (activeCoachLayoutState.isUnreserved) {
        if (el) el.innerHTML = '🚫 <strong>General Unreserved (GS):</strong> Individual seats cannot be selected.';
        if (bookBtn) {
            bookBtn.disabled = true;
            bookBtn.textContent = 'General Unreserved (Cannot Book Seats)';
        }
        return;
    }
    if (el) {
        el.innerHTML = list.length > 0
            ? list.map(s => `<span class="selected-seat-tag">${s}</span>`).join(' ')
            : 'No seats picked yet — tap any berth in 2D floorplan or inside 3D Coach (max 6)';
    }
    if (bookBtn) {
        bookBtn.disabled = false;
        bookBtn.textContent = list.length > 0
            ? `Proceed with ${list.length} Selected Seat(s) ↗`
            : 'Continue Auto-Assign ↗';
    }
}

async function loadCoachSeatGrid(trainNumber, coachId, classCode, btn, isUnreserved = false) {
    if (btn) {
        document.querySelectorAll('#coach-selector-pills .chip-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
    }
    activeCoachLayoutState = { trainNumber, coachId, classCode, isUnreserved: !!isUnreserved };
    const unresBanner = document.getElementById('coach-unreserved-banner');
    if (unresBanner) unresBanner.classList.toggle('hidden', !isUnreserved);

    const bookBtn = document.getElementById('coach-layout-book-btn');
    if (bookBtn) {
        const enumMap = { '1A': 'FIRST_AC', '2A': 'SECOND_AC', '3A': 'AC', '3E': 'THIRD_ECONOMY', 'SL': 'SLEEPER', 'CC': 'CHAIR_CAR', 'EC': 'EXECUTIVE_CHAIR_CAR', '2S': 'GENERAL' };
        bookBtn.onclick = () => {
            if (activeCoachLayoutState.isUnreserved) return;
            const chosenCsv = Array.from(selectedCoachSeatsMap[trainNumber] || []).join(', ');
            closeModal('coach-layout-modal');
            openBookingModal(trainNumber, enumMap[classCode] || 'GENERAL', chosenCsv);
        };
    }

    try {
        const res = await fetch(`/api/trains/${encodeURIComponent(trainNumber)}/coaches/${encodeURIComponent(coachId)}/seats?classCode=${encodeURIComponent(classCode)}`);
        const json = await res.json();
        if (json.success && json.data) {
            const layout = json.data;
            document.getElementById('coach-seat-meta').textContent = isUnreserved
                ? `${coachId} • Unreserved General Coach (${layout.totalSeats} Open Bench Capacity) • First-Come Walk-In Seating Only`
                : `${layout.coachId} • ${layout.rakeType} • ${layout.availableSeats}/${layout.totalSeats} Vacant • ${layout.layoutDescription}`;

            const bays = {};
            const allSeats = layout.seats || [];
            allSeats.forEach(s => {
                bays[s.bayNumber] = bays[s.bayNumber] || [];
                bays[s.bayNumber].push(s);
            });

            const pickedSet = selectedCoachSeatsMap[trainNumber] || new Set();
            const isChairLayout = (classCode === 'CC' || classCode === 'EC' || classCode === '2S');
            const makeSeatBtn = (s) => {
                const seatLabel = `${coachId}-${s.seatNumber} (${s.berthCode})`;
                const isPicked = !isUnreserved && pickedSet.has(seatLabel);
                if (isUnreserved) {
                    return `<button type="button" class="coach-berth-pill booked" style="opacity:0.65; text-decoration:none; cursor:pointer;"
                                onclick="focusCoach3dOnBay(${s.bayNumber || 1}, ${s.seatNumber}); showToast('General Coach (GS) is unreserved — walk-in seating only.', 'info');"
                                title="General Unreserved Seat #${s.seatNumber} — Cannot Reserve">#${s.seatNumber} GS</button>`;
                }
                if (s.booked) {
                    return `<button type="button" disabled class="coach-berth-pill booked quota-${s.quota.toLowerCase()}" title="Booked Seat #${s.seatNumber} (${s.berthName})">#${s.seatNumber} ${s.berthCode}</button>`;
                }
                return `<button type="button" data-seat-label="${escapeAttr(seatLabel)}"
                            class="coach-berth-pill interactive ${isPicked ? 'selected-seat' : ''} quota-${s.quota.toLowerCase()}"
                            onclick="toggleCoachSeat('${trainNumber}', '${escapeAttr(seatLabel)}', this, ${s.bayNumber || 1}, ${s.seatNumber})"
                            title="Click to stand in 3D view & pick ${seatLabel} • ${s.berthName} (${s.quota})">
                            #${s.seatNumber} ${s.berthCode}
                        </button>`;
            };

            let carriageBodyHtml = '';
            if (isChairLayout) {
                const perRow = classCode === '2S' ? 6 : (classCode === 'CC' ? 5 : 4);
                const leftCount = classCode === 'EC' ? 2 : 3;
                for (let idx = 0; idx < allSeats.length; idx += perRow) {
                    const rowSlice = allSeats.slice(idx, idx + perRow);
                    const leftSeats = rowSlice.slice(0, leftCount).map(makeSeatBtn).join('');
                    const rightSeats = rowSlice.slice(leftCount).map(makeSeatBtn).join('');
                    const rowNum = Math.floor(idx / perRow) + 1;
                    carriageBodyHtml += `
                        <div class="train-coach-chair-row">
                            <span class="coach-row-index">R${rowNum}</span>
                            <div class="coach-row-side">${leftSeats}</div>
                            <div class="coach-walk-aisle"></div>
                            <div class="coach-row-side">${rightSeats}</div>
                        </div>
                    `;
                }
            } else {
                const sortedBays = Object.keys(bays).sort((a, b) => Number(a) - Number(b));
                carriageBodyHtml = sortedBays.map(bayNum => {
                    const seats = bays[bayNum].slice().sort((a, b) => a.seatNumber - b.seatNumber);
                    const compTitle = seats[0].compartment;
                    const sideSeats = seats.filter(s => s.berthCode === 'SL' || s.berthCode === 'SU');
                    const mainSeats = seats.filter(s => s.berthCode !== 'SL' && s.berthCode !== 'SU');
                    const halfMain = Math.ceil(mainSeats.length / 2);
                    const row1Main = mainSeats.slice(0, halfMain).map(makeSeatBtn).join('');
                    const row2Main = mainSeats.slice(halfMain).map(makeSeatBtn).join('');
                    const side1 = sideSeats[0] ? makeSeatBtn(sideSeats[0]) : '';
                    const side2 = sideSeats[1] ? makeSeatBtn(sideSeats[1]) : '';
                    return `
                        <div class="train-coach-bay-band">
                            <div class="coach-bay-divider">${compTitle} &bull; Seats #${seats[0].seatNumber}–#${seats[seats.length - 1].seatNumber}</div>
                            <div class="train-coach-sleeper-row">
                                <div class="coach-main-bank">${row1Main}</div>
                                <div class="coach-walk-aisle"></div>
                                <div class="coach-side-bank">${side1}</div>
                            </div>
                            ${row2Main || side2 ? `
                            <div class="train-coach-sleeper-row" style="margin-top:5px;">
                                <div class="coach-main-bank">${row2Main}</div>
                                <div class="coach-walk-aisle"></div>
                                <div class="coach-side-bank">${side2}</div>
                            </div>` : ''}
                        </div>
                    `;
                }).join('');
            }

            const grid = document.getElementById('coach-bay-grid');
            grid.innerHTML = `
                <div class="train-coach-carriage">
                    <div class="coach-vestibule-cap">🚪 ENTRY DOOR &amp; WASHROOM &bull; COACH ${layout.coachId} (${layout.classCode}) &bull; CONTINUOUS SEATS #1 TO #${layout.totalSeats}</div>
                    <div class="coach-corridor-header ${isChairLayout ? 'chair-hdr' : ''}">
                        ${isChairLayout ? '<span></span>' : ''}
                        <span>${isChairLayout ? 'LEFT WINDOW / SEATS' : 'MAIN COMPARTMENT BERTHS'}</span>
                        <span>AISLE</span>
                        <span>${isChairLayout ? 'RIGHT SEATS / WINDOW' : (classCode === '1A' ? 'COUPÉ WALL' : 'SIDE BERTHS (SL / SU)')}</span>
                    </div>
                    <div class="coach-carriage-body">${carriageBodyHtml}</div>
                    <div class="coach-vestibule-cap rear">🚪 REAR EXIT VESTIBULE &amp; EMERGENCY WINDOW</div>
                </div>
            `;
            updateSelectedCoachSeatsSummary(trainNumber);
            if (typeof renderCoach3dScene === 'function') {
                renderCoach3dScene({ ...layout, coachId, classCode }, trainNumber, pickedSet, isUnreserved);
            }
        }
    } catch (err) {
        document.getElementById('coach-bay-grid').innerHTML = `<div style="color:#fca5a5;">Error loading seats: ${err.message}</div>`;
    }
}

// -------------------------------------------------------------
// 4. BUSES PORTAL WITH 2+1 / 2+2 INTERACTIVE SEAT PICKER
// -------------------------------------------------------------
function quickSearchBus(src, dst) {
    document.getElementById('bus-source').value = src;
    document.getElementById('bus-dest').value = dst;
    searchBusesUi();
}

async function searchBusesUi() {
    const src = document.getElementById('bus-source').value.trim();
    const dst = document.getElementById('bus-dest').value.trim();
    const out = document.getElementById('bus-results-container');
    const heading = document.getElementById('buses-results-heading');
    if (heading) heading.textContent = `BUSES: ${src.toUpperCase()} ➔ ${dst.toUpperCase()}`;
    showModeSlide('buses', 'results');
    out.innerHTML = '<div style="padding:16px; color:var(--text-muted);">Searching buses...</div>';
    try {
        const res = await fetch(`/api/buses/search?source=${encodeURIComponent(src)}&destination=${encodeURIComponent(dst)}`);
        const json = await res.json();
        const list = json.data || [];
        if (list.length === 0) {
            out.innerHTML = `<div class="glass-card" style="padding:20px; color:var(--text-muted);">No direct bus found for ${src} ➔ ${dst}. Try major hubs like Bengaluru, Goa, Coorg, Mysuru, Delhi, Manali, Chennai, Pondicherry.</div>`;
            return;
        }
        out.innerHTML = `<div class="mm-cards-grid">${list.map(b => renderBusCardHtml(b)).join('')}</div>`;
    } catch (err) {
        out.innerHTML = `<div style="color:#fca5a5;">Error searching buses: ${err.message}</div>`;
    }
}

function renderBusCardHtml(b) {
    const isSleeper = b.busType.toLowerCase().includes('sleeper');
    const layoutBadge = isSleeper ? '2+1 Upper &amp; Lower Deck (36 Berths)' : '2+2 Recliner Coach (40 Seats)';
    return `
        <div class="mm-item-card">
            <div>
                <div style="display:flex; justify-content:space-between; align-items:center; gap:8px;">
                    <strong style="color:#E9D9CA;">🚌 ${b.operator}</strong>
                    <span class="avail-status-pill available">₹${Math.round(b.fare)}</span>
                </div>
                <div style="font-size:11.5px; color:var(--text-muted); margin-top:4px;">${b.busType} &bull; ${layoutBadge}</div>
                <div style="font-size:13px; font-weight:700; margin:8px 0; color:#fff;">${b.sourceCity} (${b.departure24h}) ➔ ${b.destCity} (${b.arrival24h})</div>
                <div style="font-size:11px; color:var(--text-muted);">${formatDurationHm(b.durationMinutes)} &bull; ${b.distanceKm} km &bull; ${b.amenities}</div>
                <div style="font-size:10.5px; color:var(--text-muted); margin-top:5px;"><strong>Boarding Points:</strong> ${b.boardingPoints}</div>
            </div>
            <button type="button" class="btn-book-class" style="margin-top:10px;" onclick='openBusSeatModal(${JSON.stringify(b).replace(/'/g, "\\u0027")})'>
                🎟️ Select Seats (Upper / Lower Deck) ↗
            </button>
        </div>
    `;
}

function openBusSeatModal(b) {
    activeBusSeatModalState = { bus: b, selected: new Set() };
    const titleEl = document.getElementById('bus-seat-title');
    if (titleEl) titleEl.textContent = `${b.operator} (${b.busType}) — ${b.sourceCity} ➔ ${b.destCity}`;

    const boardSel = document.getElementById('bus-boarding-select');
    const dropSel = document.getElementById('bus-dropping-select');
    if (boardSel) {
        const bPts = String(b.boardingPoints || `${b.sourceCity} Central Stand`).split(',').map(s => s.trim()).filter(Boolean);
        boardSel.innerHTML = bPts.map(p => `<option value="${escapeAttr(p)}">${p}</option>`).join('');
    }
    if (dropSel) {
        const dPts = String(b.droppingPoints || `${b.destCity} Bus Terminal`).split(',').map(s => s.trim()).filter(Boolean);
        dropSel.innerHTML = dPts.map(p => `<option value="${escapeAttr(p)}">${p}</option>`).join('');
    }

    const deckGrid = document.getElementById('bus-deck-grid');
    if (!deckGrid) return;
    const isSleeper = b.busType.toLowerCase().includes('sleeper');
    const seed = String(b.busId || 'B').split('').reduce((a, c) => a + c.charCodeAt(0), 0);

    if (isSleeper) {
        const buildDeck = (prefix, label, hasDriver) => {
            let rows = '';
            for (let r = 1; r <= 6; r++) {
                const s1 = `${prefix}${(r * 3) - 2}`; // Single Left berth
                const d1 = `${prefix}${(r * 3) - 1}`; // Double Right 1
                const d2 = `${prefix}${(r * 3)}`;     // Double Right 2
                const makeBerth = (code) => {
                    const hash = (seed + r * 11 + code.charCodeAt(0) + code.charCodeAt(1)) % 7;
                    if (hash === 0 || hash === 3) {
                        return `<button type="button" disabled class="bus-berth booked" title="Occupied ${code}">${code}</button>`;
                    }
                    const ladies = hash === 5;
                    return `<button type="button" class="bus-berth ${ladies ? 'ladies' : ''}" onclick="toggleBusModalSeat('${code}', this)" title="${ladies ? 'Ladies Reserved ' : 'Available Sleeper '}${code}">${code}</button>`;
                };
                rows += `
                    <div class="bus-sleeper-row">
                        <div class="bus-single-col">${makeBerth(s1)}</div>
                        <div class="bus-aisle-col"></div>
                        <div class="bus-double-col">${makeBerth(d1)}${makeBerth(d2)}</div>
                    </div>
                `;
            }
            return `
                <div class="bus-deck-card">
                    <div class="bus-deck-head">
                        <strong>${label}</strong>
                        <span>${hasDriver ? '🛞 Driver Front' : '🪜 Stairs Access'}</span>
                    </div>
                    <div class="bus-deck-col-tags"><span>Single (L)</span><span>Aisle</span><span>Double Berth (R)</span></div>
                    <div class="bus-sleeper-rows">${rows}</div>
                </div>
            `;
        };
        deckGrid.innerHTML = `<div class="bus-two-decks">${buildDeck('L', 'LOWER DECK', true)}${buildDeck('U', 'UPPER DECK', false)}</div>`;
    } else {
        let rows = '';
        for (let r = 1; r <= 10; r++) {
            const cols = ['A', 'B', 'C', 'D'];
            const mk = (c) => {
                const code = `${r}${c}`;
                const hash = (seed + r * 5 + c.charCodeAt(0)) % 8;
                if (hash === 0 || hash === 4) {
                    return `<button type="button" disabled class="bus-seater-btn booked">${code}</button>`;
                }
                const ladies = hash === 6;
                return `<button type="button" class="bus-seater-btn ${ladies ? 'ladies' : ''}" onclick="toggleBusModalSeat('${code}', this)">${code}</button>`;
            };
            rows += `
                <div class="bus-seater-row">
                    <div class="bus-seater-pair">${mk('A')}${mk('B')}</div>
                    <div class="bus-aisle-col"></div>
                    <div class="bus-seater-pair">${mk('C')}${mk('D')}</div>
                </div>
            `;
        }
        deckGrid.innerHTML = `
            <div class="bus-deck-card" style="max-width:420px; margin:0 auto;">
                <div class="bus-deck-head">
                    <strong>AC RECLINER DECK (2+2 • 40 SEATS)</strong>
                    <span>🛞 Driver Front</span>
                </div>
                <div class="bus-deck-col-tags"><span>Window + Aisle</span><span>Walkway</span><span>Aisle + Window</span></div>
                <div class="bus-sleeper-rows">${rows}</div>
            </div>
        `;
    }

    updateBusModalSummary();
    document.getElementById('bus-seat-modal')?.classList.remove('hidden');
}

function toggleBusModalSeat(code, btn) {
    const set = activeBusSeatModalState.selected;
    if (set.has(code)) {
        set.delete(code);
        btn.classList.remove('selected-seat');
    } else {
        if (set.size >= 6) {
            showToast('Maximum 6 bus seats per booking.', 'error');
            return;
        }
        set.add(code);
        btn.classList.add('selected-seat');
    }
    updateBusModalSummary();
}

function updateBusModalSummary() {
    const el = document.getElementById('bus-modal-selected-summary');
    const st = activeBusSeatModalState;
    if (!el || !st.bus) return;
    const list = Array.from(st.selected);
    if (list.length === 0) {
        el.textContent = `Tap any vacant Lower/Upper berth or recliner above (₹${Math.round(st.bus.fare)}/seat)`;
        return;
    }
    const total = list.length * st.bus.fare;
    el.innerHTML = `${list.map(s => `<span class="selected-seat-tag">${s}</span>`).join(' ')} &bull; Total ₹${Math.round(total)}`;
}

async function confirmBusModalBookingUi() {
    const st = activeBusSeatModalState;
    if (!st.bus) return;
    const list = Array.from(st.selected);
    if (list.length === 0) {
        showToast('Please pick at least 1 seat or berth from the bus layout.', 'error');
        return;
    }
    const boarding = document.getElementById('bus-boarding-select')?.value || '';
    const dropping = document.getElementById('bus-dropping-select')?.value || '';
    const b = st.bus;
    const seatsCsv = list.join(', ');
    const pax = prompt(`Passenger Name for ${b.operator} (${seatsCsv} | Board: ${boarding}):`, 'Ananya Rao');
    if (!pax || !pax.trim()) return;
    const total = b.fare * list.length;
    const res = await fetch('/api/buses/book', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            busId: b.busId, operator: b.operator, seats: seatsCsv,
            source: `${b.sourceCity} (${boarding})`, destination: `${b.destCity} (${dropping})`,
            travelDate: document.getElementById('bus-date')?.value || '', passengerName: pax.trim(), fare: total
        })
    });
    const json = await res.json();
    if (json.success) {
        closeModal('bus-seat-modal');
        showToast(`✅ ${json.message} — ${seatsCsv} (₹${total.toFixed(2)})`, 'success');
        loadMultiModalHistoryUi();
    } else {
        showToast(json.message || 'Bus booking failed', 'error');
    }
}

// -------------------------------------------------------------
// 5. FLIGHTS PORTAL + INTERACTIVE AIRCRAFT SEAT PICKER
// -------------------------------------------------------------
function quickSearchFlight(src, dst) {
    document.getElementById('flight-source').value = src;
    document.getElementById('flight-dest').value = dst;
    searchFlightsUi();
}

async function searchFlightsUi() {
    const src = document.getElementById('flight-source').value.trim();
    const dst = document.getElementById('flight-dest').value.trim();
    const out = document.getElementById('flight-results-container');
    const heading = document.getElementById('flights-results-heading');
    if (heading) heading.textContent = `FLIGHTS: ${src.toUpperCase()} ➔ ${dst.toUpperCase()}`;
    showModeSlide('flights', 'results');
    out.innerHTML = '<div style="padding:16px; color:var(--text-muted);">Searching domestic airports...</div>';
    try {
        const res = await fetch(`/api/flights/search?source=${encodeURIComponent(src)}&destination=${encodeURIComponent(dst)}`);
        const json = await res.json();
        const list = json.data || [];
        if (list.length === 0) {
            out.innerHTML = `<div class="glass-card" style="padding:20px; color:var(--text-muted);">No flights found for ${src} ➔ ${dst}. Try IATA codes DEL, BLR, BOM, MAA, HYD, CCU, GOI.</div>`;
            return;
        }
        out.innerHTML = `<div class="mm-cards-grid">${list.map(f => `
            <div class="mm-item-card">
                <div>
                    <div style="display:flex; justify-content:space-between; align-items:center;">
                        <strong style="color:#E9D9CA;">✈️ ${f.airlineName} (${f.flightCode})</strong>
                        <span class="occupancy-pill">${f.stops === 0 ? 'Non-Stop' : '1 Stop via ' + f.viaIata}</span>
                    </div>
                    <div style="font-size:13px; font-weight:700; margin:8px 0; color:#fff;">
                        ${f.sourceIata} ${f.departure24h} ➔ ${f.destIata} ${f.arrival24h}
                    </div>
                    <div style="font-size:11.5px; color:var(--text-muted);">${f.sourceCity} ➔ ${f.destCity} • ${formatDurationHm(f.durationMinutes)}</div>
                    <div style="font-size:11px; color:var(--text-muted); margin-top:4px;">Cabin Baggage: 7 kg • Check-in: 15 kg</div>
                </div>
                <div style="display:flex; flex-direction:column; gap:6px; margin-top:8px;">
                    <div style="display:flex; gap:8px;">
                        <button type="button" class="btn-book-class" style="flex:1;" onclick="bookFlightUi('${escapeAttr(f.flightCode)}','${escapeAttr(f.airlineName)}','${f.sourceIata}','${f.destIata}','Economy',${f.economyFare})">Economy ₹${Math.round(f.economyFare)}</button>
                        <button type="button" class="btn-card-schedule" style="flex:1;" onclick="bookFlightUi('${escapeAttr(f.flightCode)}','${escapeAttr(f.airlineName)}','${f.sourceIata}','${f.destIata}','Business',${f.businessFare})">Business ₹${Math.round(f.businessFare)}</button>
                    </div>
                    <button type="button" class="btn-card-schedule" onclick="openFlightSeatModal('${escapeAttr(f.flightCode)}','${escapeAttr(f.airlineName)}','${f.sourceIata}','${f.destIata}',${f.economyFare},${f.businessFare})">🎟️ Select Flight Seats (Cabin Map)</button>
                </div>
            </div>
        `).join('')}</div>`;
    } catch (err) {
        out.innerHTML = `<div style="color:#fca5a5;">Error loading flights: ${err.message}</div>`;
    }
}

function openFlightSeatModal(flightCode, airlineName, sourceIata, destIata, economyFare, businessFare) {
    activeFlightSeatState = {
        flightCode, airlineName, sourceIata, destIata, economyFare, businessFare,
        selected: new Set()
    };
    const titleEl = document.getElementById('flight-seat-title');
    if (titleEl) titleEl.textContent = `${airlineName} ${flightCode} (${sourceIata} ➔ ${destIata}) — CABIN SEAT MAP`;
    const grid = document.getElementById('flight-seat-grid');
    if (!grid) return;

    const hashSeed = String(flightCode).split('').reduce((a, c) => a + c.charCodeAt(0), 0);
    let rowsHtml = `
        <div class="fuselage-banner">✈️ COCKPIT &bull; FORWARD GALLEY &amp; LAVATORY</div>
        <div class="aircraft-col-headers">
            <span class="row-num"></span>
            <div class="cabin-side"><span>A<i>Win</i></span><span>B<i>Mid</i></span><span>C<i>Ais</i></span></div>
            <div class="cabin-aisle-label">AISLE</div>
            <div class="cabin-side"><span>D<i>Ais</i></span><span>E<i>Mid</i></span><span>F<i>Win</i></span></div>
        </div>
    `;
    for (let r = 1; r <= 18; r++) {
        const isBiz = r <= 2;
        const isExit = r === 12;
        if (r === 3) {
            rowsHtml += `<div class="fuselage-divider">MAIN ECONOMY CABIN (3-3 CONFIGURATION)</div>`;
        }
        if (isExit) {
            rowsHtml += `<div class="fuselage-divider exit-row">🚪 OVERWING EMERGENCY EXIT &bull; XL EXTRA LEGROOM ROW 12 (+₹500)</div>`;
        }
        const leftCols = isBiz ? ['A', 'C'] : ['A', 'B', 'C'];
        const rightCols = isBiz ? ['D', 'F'] : ['D', 'E', 'F'];
        const makeSeat = (col) => {
            const seatId = `${r}${col}`;
            const occupied = ((r * 7 + col.charCodeAt(0) + hashSeed) % 5) === 0;
            if (occupied) {
                return `<button type="button" disabled class="coach-berth-pill booked flight-seat-tile ${isBiz ? 'biz-tile' : ''}" title="Occupied ${seatId}">${seatId}</button>`;
            }
            const tag = isBiz ? `Business Seat ${seatId} (₹${Math.round(businessFare)})`
                : (isExit ? `XL Exit Row Seat ${seatId} (₹${Math.round(economyFare + 500)})` : `Economy Seat ${seatId} (₹${Math.round(economyFare)})`);
            return `<button type="button" class="coach-berth-pill interactive flight-seat-tile ${(isBiz || isExit) ? 'quota-lb' : ''} ${isBiz ? 'biz-tile' : ''}"
                        onclick="toggleFlightSeat('${seatId}', this)" title="${tag}">
                        ${seatId}
                    </button>`;
        };
        rowsHtml += `
            <div class="aircraft-row ${isBiz ? 'biz-row' : ''} ${isExit ? 'xl-row' : ''}">
                <span class="row-num">${r}</span>
                <div class="cabin-side ${isBiz ? 'biz-side' : ''}">${leftCols.map(makeSeat).join('')}</div>
                <div class="cabin-aisle"></div>
                <div class="cabin-side ${isBiz ? 'biz-side' : ''}">${rightCols.map(makeSeat).join('')}</div>
            </div>
        `;
    }
    rowsHtml += `<div class="fuselage-banner" style="margin-top:8px;">REAR GALLEY &amp; LAVATORIES</div>`;
    grid.innerHTML = rowsHtml;
    updateFlightSeatsSummary();
    document.getElementById('flight-seat-modal')?.classList.remove('hidden');
}

function toggleFlightSeat(seatId, btn) {
    const set = activeFlightSeatState.selected;
    if (set.has(seatId)) {
        set.delete(seatId);
        btn.classList.remove('selected-seat');
    } else {
        if (set.size >= 6) {
            showToast('Maximum 6 seats per flight booking.', 'error');
            return;
        }
        set.add(seatId);
        btn.classList.add('selected-seat');
    }
    updateFlightSeatsSummary();
}

function getFlightSeatFare(seatId, st) {
    const rowNum = parseInt(seatId, 10) || 5;
    if (rowNum <= 2) return st.businessFare;
    if (rowNum === 12) return st.economyFare + 500;
    return st.economyFare;
}

function updateFlightSeatsSummary() {
    const el = document.getElementById('flight-selected-summary');
    const st = activeFlightSeatState;
    const list = Array.from(st.selected);
    if (!el) return;
    if (list.length === 0) {
        el.textContent = 'Tap any seat (Rows 1-2 Front Business 2-2, Row 12 XL Exit, Rows 3-18 Economy 3-3)';
        return;
    }
    const total = list.reduce((sum, s) => sum + getFlightSeatFare(s, st), 0);
    el.innerHTML = `${list.map(s => `<span class="selected-seat-tag">${s}</span>`).join(' ')} &bull; Total ₹${Math.round(total)}`;
}

async function confirmFlightSelectedSeatsUi() {
    const st = activeFlightSeatState;
    const list = Array.from(st.selected);
    if (list.length === 0) {
        showToast('Please select at least 1 seat from the aircraft cabin map.', 'error');
        return;
    }
    const hasBiz = list.some(s => (parseInt(s, 10) || 5) <= 2);
    const cabinClass = `${hasBiz ? 'Business/Stretch' : 'Economy'} (${list.join(',')})`;
    const total = list.reduce((sum, s) => sum + getFlightSeatFare(s, st), 0);
    closeModal('flight-seat-modal');
    await bookFlightUi(st.flightCode, st.airlineName, st.sourceIata, st.destIata, cabinClass, total);
}

async function bookFlightUi(flightCode, airlineName, source, destination, cabinClass, fare) {
    const pax = prompt(`Passenger Name for ${airlineName} ${flightCode} (${cabinClass}):`, 'Rohan Mehta');
    if (!pax || !pax.trim()) return;
    const res = await fetch('/api/flights/book', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ flightCode, airlineName, source, destination, cabinClass, fare, travelDate: document.getElementById('flight-date')?.value || '', passengerName: pax.trim() })
    });
    const json = await res.json();
    if (json.success) {
        showToast(`✅ ${json.message} — ${cabinClass} (₹${fare.toFixed(2)})`, 'success');
        loadMultiModalHistoryUi();
    } else {
        showToast(json.message || 'Flight booking failed', 'error');
    }
}

// -------------------------------------------------------------
// 6. METRO RAIL (8 INDIAN CITIES)
// -------------------------------------------------------------
function getMetroLineStyle(lineName) {
    const low = String(lineName || '').toLowerCase();
    if (low.includes('yellow')) return 'background:rgba(234,179,8,0.18); border-color:rgba(250,204,21,0.55); color:#fde047;';
    if (low.includes('pink')) return 'background:rgba(236,72,153,0.18); border-color:rgba(244,114,182,0.55); color:#f9a8d4;';
    if (low.includes('purple')) return 'background:rgba(168,85,247,0.18); border-color:rgba(192,132,252,0.55); color:#d8b4fe;';
    if (low.includes('green')) return 'background:rgba(34,197,94,0.18); border-color:rgba(74,222,128,0.55); color:#86efac;';
    if (low.includes('blue')) return 'background:rgba(59,130,246,0.2); border-color:rgba(96,165,250,0.55); color:#93c5fd;';
    if (low.includes('red')) return 'background:rgba(239,68,68,0.18); border-color:rgba(248,113,113,0.55); color:#fca5a5;';
    if (low.includes('magenta')) return 'background:rgba(217,70,239,0.18); border-color:rgba(232,121,249,0.55); color:#f0abfc;';
    if (low.includes('violet')) return 'background:rgba(139,92,246,0.18); border-color:rgba(167,139,250,0.55); color:#c4b5fd;';
    if (low.includes('orange') || low.includes('airport')) return 'background:rgba(244,114,30,0.22); border-color:rgba(244,114,30,0.55); color:#fdba74;';
    if (low.includes('aqua') || low.includes('grey')) return 'background:rgba(6,182,212,0.18); border-color:rgba(34,211,238,0.55); color:#67e8f9;';
    return 'background:rgba(77,96,128,0.28); border-color:rgba(233,217,202,0.35); color:#E9D9CA;';
}

async function loadMetroStationsUi(city, autoRoute = false) {
    const fromSel = document.getElementById('metro-from-select');
    const toSel = document.getElementById('metro-to-select');
    if (!fromSel || !toSel) return;
    try {
        const res = await fetch(`/api/metro/stations?city=${encodeURIComponent(city)}`);
        const json = await res.json();
        const sts = json.data || [];
        const opts = sts.map(s => `<option value="${escapeAttr(s.name)}">${s.name} (${s.lines})</option>`).join('');
        fromSel.innerHTML = opts;
        toSel.innerHTML = opts;
        if (sts.length > 5) toSel.selectedIndex = Math.min(sts.length - 1, 5);
        window._latestMetroLines = Array.from(new Set(
            sts.flatMap(s => String(s.lines || '').split(',').map(x => x.trim()).filter(Boolean))
        ));
        if (autoRoute) {
            findMetroRouteUi();
        }
    } catch (ignored) {}
}

async function findMetroRouteUi() {
    const city = document.getElementById('metro-city-select')?.value || 'Bengaluru';
    const from = document.getElementById('metro-from-select')?.value || '';
    const to = document.getElementById('metro-to-select')?.value || '';
    const out = document.getElementById('metro-route-container');
    const heading = document.getElementById('metro-results-heading');
    if (heading) heading.textContent = `${city.toUpperCase()} METRO: ${from} ➔ ${to}`;
    showModeSlide('metro', 'results');
    if (!out || !from || !to) return;

    const allLinesHtml = (window._latestMetroLines || []).map(ln =>
        `<span class="metro-leg-pill" style="${getMetroLineStyle(ln)} padding:3px 9px; font-size:10.5px;">● ${ln}</span>`
    ).join('');

    try {
        const res = await fetch(`/api/metro/route?city=${encodeURIComponent(city)}&from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`);
        const json = await res.json();
        if (!json.success || !json.data) {
            out.innerHTML = `
                ${allLinesHtml ? `<div style="margin-bottom:10px; display:flex; flex-wrap:wrap; gap:6px; align-items:center;"><span style="font-size:11px; color:var(--text-muted); font-weight:700;">Active Lines:</span>${allLinesHtml}</div>` : ''}
                <div style="padding:14px; color:#fca5a5;">${json.message || 'Select two different stations.'}</div>`;
            return;
        }
        const r = json.data;
        const legsHtml = (r.legs || []).map(l => `
            <span class="metro-leg-pill" style="${getMetroLineStyle(l.lineName)}">🚇 ${l.lineName}: ${l.fromStation} ➔ ${l.toStation} (${l.stops} stops • ${l.minutes}m)</span>
        `).join('');
        out.innerHTML = `
            ${allLinesHtml ? `<div style="margin-bottom:12px; display:flex; flex-wrap:wrap; gap:6px; align-items:center;"><span style="font-size:11px; color:var(--text-muted); font-weight:700;">Active ${r.city} Lines:</span>${allLinesHtml}</div>` : ''}
            <div class="mm-item-card">
                <div style="display:flex; justify-content:space-between; flex-wrap:wrap; gap:8px; align-items:center;">
                    <div>
                        <h4 style="color:#E9D9CA;">${r.city} Metro: ${r.fromStation} ➔ ${r.toStation}</h4>
                        <div style="font-size:12px; color:var(--text-muted);">${r.totalStations} Stations &bull; ${r.interchanges} Interchange(s) &bull; ${r.distanceKm} km &bull; ~${r.estimatedMinutes} min</div>
                    </div>
                    <div style="display:flex; align-items:center; gap:10px;">
                        <strong style="font-size:18px; color:#34d399;">₹${r.fare.toFixed(0)}</strong>
                        <button type="button" class="btn-book-class" onclick="bookMetroUi('${escapeAttr(r.city)}','${escapeAttr(r.fromStation)}','${escapeAttr(r.toStation)}',${r.fare})">Issue QR Metro Pass</button>
                    </div>
                </div>
                <div style="margin-top:8px;">${legsHtml}</div>
                <div style="font-size:11.5px; color:var(--text-primary); background:rgba(77,96,128,0.22); border:1px solid rgba(233,217,202,0.18); padding:10px 12px; border-radius:10px; margin-top:10px; line-height:1.6;">
                    <strong>Station Sequence:</strong> ${(r.stationPath || []).join(' ➔ ')}
                </div>
            </div>
        `;
    } catch (err) {
        out.innerHTML = `<div style="color:#fca5a5;">Metro routing error: ${err.message}</div>`;
    }
}

async function bookMetroUi(city, from, to, fare) {
    const pax = prompt(`Passenger Name for ${city} Metro QR Pass:`, 'Commuter');
    if (!pax || !pax.trim()) return;
    const res = await fetch('/api/metro/book', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ city, from, to, fare, passengerName: pax.trim() })
    });
    const json = await res.json();
    if (json.success) {
        showToast(`✅ ${json.message} (QR Ready)`, 'success');
        loadMultiModalHistoryUi();
    }
}

// -------------------------------------------------------------
// 7. AREA-ZONED CABS MODULE + OPENSTREETMAP + OSRM + UBER DEEP LINK
// -------------------------------------------------------------
function openCabForCity(cityQuery) {
    const low = String(cityQuery || '').toLowerCase();
    const cityKeys = Object.keys(CAB_ZONES_BY_CITY);
    const matched = cityKeys.find(c => low.includes(c.toLowerCase())) || 'Bengaluru';
    const sel = document.getElementById('cab-city-select');
    if (sel) {
        sel.value = matched;
        loadCabAreasForCity(matched);
    }
}

function loadCabAreasForCity(city) {
    const areas = CAB_ZONES_BY_CITY[city] || CAB_ZONES_BY_CITY.Bengaluru;
    const fromSel = document.getElementById('cab-from-area');
    const toSel = document.getElementById('cab-to-area');
    if (!fromSel || !toSel) return;
    const opts = areas.map((a, idx) => `<option value="${idx}">${a.name}</option>`).join('');
    fromSel.innerHTML = opts;
    toSel.innerHTML = opts;
    if (areas.length > 1) toSel.selectedIndex = 1;
}

async function estimateCabUi() {
    const city = document.getElementById('cab-city-select')?.value || 'Bengaluru';
    const areas = CAB_ZONES_BY_CITY[city] || CAB_ZONES_BY_CITY.Bengaluru;
    const fromIdx = parseInt(document.getElementById('cab-from-area')?.value || '0', 10) || 0;
    const toIdx = parseInt(document.getElementById('cab-to-area')?.value || '1', 10) || 0;
    const fromZone = areas[fromIdx] || areas[0];
    const toZone = areas[toIdx] || areas[areas.length - 1];
    const vehicle = document.getElementById('cab-vehicle')?.value || 'SEDAN';
    const out = document.getElementById('cab-result-container');
    const heading = document.getElementById('cabs-results-heading');
    if (heading) heading.textContent = `${city.toUpperCase()}: ${fromZone.name} ➔ ${toZone.name}`;
    showModeSlide('cabs', 'results');

    try {
        const res = await fetch(`/api/cab/estimate?from=${encodeURIComponent(fromZone.name)}&to=${encodeURIComponent(toZone.name)}&vehicle=${encodeURIComponent(vehicle)}`
            + `&fromLat=${fromZone.lat}&fromLng=${fromZone.lng}&toLat=${toZone.lat}&toLng=${toZone.lng}`);
        const json = await res.json();
        if (!json.success || !json.data) return;
        const c = json.data;
        const uberUrl = `https://m.uber.com/ul/?action=setPickup&pickup[latitude]=${fromZone.lat}&pickup[longitude]=${fromZone.lng}`
            + `&pickup[nickname]=${encodeURIComponent(fromZone.name)}`
            + `&dropoff[latitude]=${toZone.lat}&dropoff[longitude]=${toZone.lng}&dropoff[nickname]=${encodeURIComponent(toZone.name)}`;
        const osmUrl = `https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=${fromZone.lat}%2C${fromZone.lng}%3B${toZone.lat}%2C${toZone.lng}`;

        out.innerHTML = `
            <div class="mm-item-card">
                <div style="display:flex; justify-content:space-between; flex-wrap:wrap; gap:14px; align-items:center;">
                    <div>
                        <span class="card-kicker">${city.toUpperCase()} ZONE SERVICE &bull; NO SEAT LAYOUT NEEDED</span>
                        <h4 style="color:#E9D9CA; margin-top:2px;">🚕 ${c.vehicleType} — ${c.pickupType}</h4>
                        <div style="font-size:13px; margin-top:6px; color:#fff;"><strong>Pickup Sector:</strong> ${fromZone.name}</div>
                        <div style="font-size:13px; color:#fff;"><strong>Drop Sector:</strong> ${toZone.name}</div>
                        <div id="cab-fare-summary-meta" style="font-size:12px; color:var(--text-muted); margin-top:6px;">
                            Road Distance: <strong>${c.distanceKm} km</strong> &bull; Est. Drive: <strong>${formatDurationHm(c.estimatedMinutes)}</strong> &bull; Base ₹${c.baseFare} + Distance ₹${c.distanceCharge}
                        </div>
                    </div>
                    <div style="text-align:right; display:flex; flex-direction:column; gap:8px; align-items:flex-end;">
                        <div style="font-size:22px; font-weight:800; color:#34d399;">₹${c.totalFare.toFixed(0)}</div>
                        <div style="display:flex; flex-wrap:wrap; gap:8px; justify-content:flex-end;">
                            <button type="button" class="btn-book-class" onclick="bookCabUi('${escapeAttr(c.vehicleType)}','${escapeAttr(fromZone.name)}','${escapeAttr(toZone.name)}',${c.totalFare})">Confirm Trial Cab &amp; OTP ➔</button>
                            <a href="${uberUrl}" target="_blank" rel="noopener noreferrer" class="btn-card-schedule" style="text-decoration:none; background:rgba(244,114,30,0.2); border-color:rgba(244,114,30,0.55); color:#fff;">Open Uber App ↗</a>
                            <a href="${osmUrl}" target="_blank" rel="noopener noreferrer" class="btn-card-schedule" style="text-decoration:none;">OpenStreetMap Route ↗</a>
                        </div>
                    </div>
                </div>
            </div>
        `;
        renderCabLiveMap(city, fromZone, toZone, c.distanceKm, c.estimatedMinutes);
    } catch (err) {
        out.innerHTML = `<div style="color:#fca5a5;">Cab estimate error: ${err.message}</div>`;
    }
}

async function renderCabLiveMap(city, fromZone, toZone, fallbackKm, fallbackMin) {
    const mapEl = document.getElementById('cab-live-map');
    const statsEl = document.getElementById('cab-map-route-stats');
    if (!mapEl) return;

    if (cabAnimInterval) {
        clearInterval(cabAnimInterval);
        cabAnimInterval = null;
    }
    if (cabLeafletMap) {
        cabLeafletMap.remove();
        cabLeafletMap = null;
    }

    if (!window.L) {
        mapEl.innerHTML = `<div style="padding:24px; text-align:center; color:var(--text-muted);">Live Sector Route (${city}): ${fromZone.name} (${fromZone.lat.toFixed(4)}, ${fromZone.lng.toFixed(4)}) ➔ ${toZone.name} (${toZone.lat.toFixed(4)}, ${toZone.lng.toFixed(4)}) • ~${fallbackKm} km</div>`;
        if (statsEl) statsEl.textContent = `📍 ${city}: ${fallbackKm} km • ~${fallbackMin} min (Offline Fallback)`;
        return;
    }

    cabLeafletMap = L.map(mapEl, { zoomControl: true }).fitBounds(
        [[fromZone.lat, fromZone.lng], [toZone.lat, toZone.lng]],
        { padding: [36, 36] }
    );
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap • OSRM',
        maxZoom: 18
    }).addTo(cabLeafletMap);

    setTimeout(() => { cabLeafletMap && cabLeafletMap.invalidateSize(); }, 260);

    L.circleMarker([fromZone.lat, fromZone.lng], { radius: 8, color: '#E9D9CA', fillColor: '#34d399', fillOpacity: 1, weight: 2 })
        .bindPopup(`Pickup: ${fromZone.name}`).addTo(cabLeafletMap);
    L.circleMarker([toZone.lat, toZone.lng], { radius: 8, color: '#ffffff', fillColor: '#F4721E', fillOpacity: 1, weight: 2 })
        .bindPopup(`Drop: ${toZone.name}`).addTo(cabLeafletMap);

    let routeCoords = [[fromZone.lat, fromZone.lng], [toZone.lat, toZone.lng]];
    let liveDistKm = fallbackKm;
    let liveMin = fallbackMin;

    try {
        const osrmUrl = `https://router.project-osrm.org/route/v1/driving/${fromZone.lng},${fromZone.lat};${toZone.lng},${toZone.lat}?overview=full&geometries=geojson`;
        const res = await fetch(osrmUrl);
        const rJson = await res.json();
        if (rJson.routes && rJson.routes.length > 0) {
            const rt = rJson.routes[0];
            routeCoords = (rt.geometry.coordinates || []).map(pt => [pt[1], pt[0]]);
            liveDistKm = Math.round((rt.distance / 1000) * 10) / 10;
            liveMin = Math.max(4, Math.round(rt.duration / 60));
        }
    } catch (ignored) {}

    L.polyline(routeCoords, { color: '#F4721E', weight: 4, opacity: 0.9 }).addTo(cabLeafletMap);
    if (statsEl) {
        statsEl.textContent = `📍 ${city} Live OSRM Corridor: ${liveDistKm} km • ~${liveMin} min drive • 6 Active Cabs Nearby`;
    }

    // Live animated roaming cab icon along OSRM route + nearby idle cabs around pickup sector
    const cabIcon = L.divIcon({ className: 'live-cab-pin', html: '🚕', iconSize: [24, 24], iconAnchor: [12, 12] });
    const movingCab = L.marker(routeCoords[0], { icon: cabIcon }).addTo(cabLeafletMap);
    [[-0.005, 0.004], [0.004, -0.006], [0.007, 0.005]].forEach(([dLat, dLng], i) => {
        L.marker([fromZone.lat + dLat, fromZone.lng + dLng], { icon: cabIcon })
            .bindPopup(`Nearby Cab #${i + 1} • ${2 + i} min away`).addTo(cabLeafletMap);
    });

    let stepIdx = 0;
    cabAnimInterval = setInterval(() => {
        if (!cabLeafletMap || routeCoords.length < 2) return;
        stepIdx = (stepIdx + Math.max(1, Math.floor(routeCoords.length / 40))) % routeCoords.length;
        movingCab.setLatLng(routeCoords[stepIdx]);
    }, 650);
}

async function bookCabUi(vehicleType, from, to, fare) {
    const pax = prompt(`Passenger Name for ${vehicleType} Cab Pickup:`, 'Traveller');
    if (!pax || !pax.trim()) return;
    const res = await fetch('/api/cab/book', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ vehicleType, from, to, fare, passengerName: pax.trim() })
    });
    const json = await res.json();
    if (json.success) {
        showToast(`✅ ${json.message}`, 'success');
        loadMultiModalHistoryUi();
    }
}

// -------------------------------------------------------------
// 8. DESIGNATED VACATION PLANNER (A -> B: ROOMS + PLACES + ITINERARY)
// -------------------------------------------------------------
function openVacationForDestination(source, destination) {
    document.getElementById('vac-source').value = source;
    document.getElementById('vac-dest').value = destination;
    switchTab('vacation-tab');
    loadVacationPlanUi();
}

function quickPlanVacation(src, dst) {
    document.getElementById('vac-source').value = src;
    document.getElementById('vac-dest').value = dst;
    loadVacationPlanUi();
}

async function loadVacationPlanUi() {
    const src = document.getElementById('vac-source')?.value.trim() || 'Bengaluru';
    const dst = document.getElementById('vac-dest')?.value.trim() || 'Goa';
    const days = document.getElementById('vac-days')?.value || 3;
    const travelers = document.getElementById('vac-travelers')?.value || 2;
    const budget = document.getElementById('vac-budget')?.value || 'COMFORT';
    const date = document.getElementById('travel-date')?.value || '';
    const out = document.getElementById('vacation-plan-container');
    const heading = document.getElementById('vacation-results-heading');
    if (heading) heading.textContent = `VACATION PLANNER: ${src.toUpperCase()} ➔ ${dst.toUpperCase()}`;
    showModeSlide('vacation', 'results');
    if (!out) return;

    out.innerHTML = `<div style="padding:24px; text-align:center;">Building complete ${days}-day vacation plan from ${src} to ${dst}...</div>`;
    try {
        const res = await fetch(`/api/vacation/plan?source=${encodeURIComponent(src)}&destination=${encodeURIComponent(dst)}&days=${days}&travelers=${travelers}&budget=${budget}&date=${encodeURIComponent(date)}`);
        const json = await res.json();
        if (!json.success || !json.data) {
            out.innerHTML = `<div style="color:#c62828;">Could not generate vacation plan.</div>`;
            return;
        }
        const p = json.data;
        activeVacationPlan = p;
        customItinerarySelectedPlaces = new Set((p.places || []).slice(0, p.days * 3).map(x => x.name));
        renderVacationPlan(out, p);
    } catch (err) {
        out.innerHTML = `<div style="color:#c62828;">Vacation planner error: ${err.message}</div>`;
    }
}

function renderVacationPlan(container, p) {
    const b = p.budget || {};
    const t = p.transport || {};
    const nights = b.nights || Math.max(1, p.days - 1);

    const roomsHtml = (p.rooms || []).map(h => `
        <div class="mm-item-card">
            <div>
                <div style="display:flex; justify-content:space-between; gap:8px;">
                    <strong style="color:#fff;">🏨 ${h.name}</strong>
                    <span class="avail-status-pill available">${h.availableRooms} Rooms</span>
                </div>
                <div style="font-size:11.5px; color:var(--text-muted); margin-top:3px;">${'⭐'.repeat(Math.max(1, Math.min(5, h.starRating)))} &bull; Rating ${h.reviewRating}/5 (${h.reviewCount} reviews)</div>
                <div style="font-size:11.5px; color:var(--text-primary); margin-top:4px;">${h.roomType} &bull; ${h.location} (${h.distanceKm} km from ${h.landmark})</div>
                <div style="font-size:10.5px; color:#6ee7b7; margin-top:4px;">${h.amenities}</div>
            </div>
            <div style="display:flex; justify-content:space-between; align-items:center; border-top:1px dashed rgba(255,255,255,0.12); padding-top:8px;">
                <div><strong>₹${Math.round(h.pricePerNight)}</strong> <span style="font-size:10.5px; color:var(--text-muted);">+ ₹${Math.round(h.tax)} tax/night</span></div>
                <button type="button" class="btn-book-class" onclick="bookHotelRoomUi('${escapeAttr(h.name)}','${escapeAttr(h.roomType)}','${escapeAttr(p.destCity)}',${nights},${(h.pricePerNight + h.tax) * nights})">Book Room ↗</button>
            </div>
        </div>
    `).join('');

    const placesHtml = (p.places || []).map(pl => {
        const picked = customItinerarySelectedPlaces.has(pl.name);
        return `
            <div class="mm-item-card">
                <div>
                    <div style="display:flex; justify-content:space-between; gap:8px;">
                        <strong style="color:#E9D9CA;">📍 ${pl.name}</strong>
                        <span class="occupancy-pill">★ ${pl.rating}</span>
                    </div>
                    <div style="font-size:11.5px; color:var(--text-muted); margin-top:3px;">${pl.category} • ${pl.significance}</div>
                    <div style="font-size:11px; color:var(--text-primary); margin-top:4px;">Entry: <strong>${pl.entryFeeInr > 0 ? '₹' + pl.entryFeeInr : 'Free'}</strong> • Visit: ${pl.visitHours}h • Best: ${pl.bestTime} • Off: ${pl.weeklyOff}</div>
                </div>
                <button type="button" class="btn-card-schedule" style="${picked ? 'background:rgba(16,185,129,0.22);color:#6ee7b7;border-color:rgba(52,211,153,0.45);' : ''}" onclick="togglePlaceInItinerary('${escapeAttr(pl.name)}')">
                    ${picked ? '✓ Added to My Plan' : '+ Add to Itinerary'}
                </button>
            </div>
        `;
    }).join('');

    const itinHtml = (p.itinerary || []).map(day => `
        <div class="coach-bay-card" style="margin-bottom:8px;">
            <strong style="color:#E9D9CA;">Day ${day.day}: ${day.title}</strong>
            <div style="margin-top:6px; font-size:12px;">
                ${(day.slots || []).map(s => `
                    <div style="padding:4px 0; border-bottom:1px dashed rgba(255,255,255,0.1);">
                        <strong>${s.time}</strong> — ${s.place} <span style="color:var(--text-muted);">(${s.category}, ${s.durationHrs}h, ${s.entryFeeInr > 0 ? '₹' + s.entryFeeInr : 'Free'})</span>
                    </div>
                `).join('')}
            </div>
        </div>
    `).join('');

    const svgMap = buildDestinationMiniMapSvg(p);

    container.innerHTML = `
        <div style="background:rgba(77,96,128,0.24); border:1px solid rgba(233,217,202,0.26); border-radius:14px; padding:16px 18px; margin-bottom:16px; display:flex; justify-content:space-between; flex-wrap:wrap; gap:12px; align-items:center;">
            <div>
                <h3 style="color:#fff;">${p.sourceCity} ➔ ${p.destCity}, ${p.destState} (${p.days} Days / ${nights} Nights)</h3>
                <div style="font-size:12.5px; color:var(--text-primary); margin-top:4px;">🚆 <strong>Transit Sync:</strong> ${p.arrivalSummary}</div>
                <div style="font-size:11px; color:var(--text-muted); margin-top:2px;">Available Options: ${t.directTrainCount || 0} Direct Trains • ${t.interchangeCount || 0} Interchange Trains • ${t.flightCount || 0} Flights • ${t.busCount || 0} Buses</div>
            </div>
            <div style="text-align:right;">
                <div style="font-size:11px; color:var(--text-muted); font-weight:700;">EST. TOTAL TRIP BUDGET (${p.travelers} PAX)</div>
                <div style="font-size:22px; font-weight:800; color:#6ee7b7;">₹${Math.round(b.totalCost || 0).toLocaleString('en-IN')}</div>
                <div style="font-size:11px; color:var(--text-muted);">₹${Math.round(b.perPersonCost || 0).toLocaleString('en-IN')} / person</div>
                <button type="button" class="btn-card-schedule" style="margin-top:6px;" onclick="printVacationDossier()">🖨️ Print Trip Dossier</button>
            </div>
        </div>

        <div class="vacation-section-grid">
            <div>
                <h4 style="color:#fff; margin-bottom:8px;">🗓️ Auto-Generated Day-by-Day Itinerary</h4>
                ${itinHtml}
                <h4 style="color:#fff; margin:12px 0 6px;">🍜 Local Cuisine &amp; City Transit Tips in ${p.destCity}</h4>
                <ul style="font-size:12px; padding-left:18px; color:var(--text-muted); line-height:1.7;">
                    ${(p.localFoodTips || []).map(tip => `<li>${tip}</li>`).join('')}
                </ul>
            </div>
            <div>
                <h4 style="color:#fff; margin-bottom:8px;">🗺️ ${p.destCity} Hub &amp; Sightseeing Map</h4>
                ${svgMap}
                <div class="coach-bay-card" style="margin-top:10px; font-size:12px;">
                    <strong style="color:#E9D9CA;">💰 Itemized Budget Breakdown</strong>
                    <div style="display:grid; grid-template-columns:1fr auto; gap:4px; margin-top:6px;">
                        <span>Round-Trip Transport (${p.travelers} pax)</span><strong>₹${Math.round(b.roundTripTransport || 0)}</strong>
                        <span>Hotel Stay (${nights} nights, ${b.roomsNeeded} room)</span><strong>₹${Math.round(b.hotelStay || 0)}</strong>
                        <span>Attraction Entry Fees</span><strong>₹${Math.round(b.attractionFees || 0)}</strong>
                        <span>Local Metro &amp; Cab Transfers</span><strong>₹${Math.round(b.localMetroAndCab || 0)}</strong>
                        <span>Local Food &amp; Dining</span><strong>₹${Math.round(b.foodAndDining || 0)}</strong>
                    </div>
                </div>
            </div>
        </div>

        <h4 style="color:#fff; margin:18px 0 10px;">🏨 Rooms Available in ${p.destCity} (${(p.rooms || []).length} properties)</h4>
        <div class="mm-cards-grid">${roomsHtml}</div>

        <h4 style="color:#6ee7b7; margin:18px 0 10px;">📸 Places to See in ${p.destCity} (${(p.places || []).length} attractions)</h4>
        <div class="mm-cards-grid">${placesHtml}</div>
    `;
}

function buildDestinationMiniMapSvg(p) {
    const places = (p.places || []).slice(0, 6);
    const cx = 210, cy = 122;
    const pts = places.map((pl, idx) => {
        const angle = (idx / Math.max(1, places.length)) * Math.PI * 2 - Math.PI / 2;
        const x = Math.round(cx + Math.cos(angle) * 128);
        const y = Math.round(cy + Math.sin(angle) * 72);
        const label = pl.name.length > 16 ? pl.name.slice(0, 15) + '…' : pl.name;
        const textY = Math.sin(angle) > 0.3 ? y + 15 : y - 10;
        return `<line x1="${cx}" y1="${cy}" x2="${x}" y2="${y}" stroke="rgba(233,217,202,0.38)" stroke-dasharray="3,3" />
                <circle cx="${x}" cy="${y}" r="6" fill="#34d399" />
                <text x="${x}" y="${textY}" font-size="9" text-anchor="middle" fill="#a7f3d0" font-weight="700">${label}</text>`;
    }).join('');
    return `
        <svg viewBox="0 0 420 245" style="width:100%; background:linear-gradient(135deg,rgba(25,35,51,0.92),rgba(77,96,128,0.78)); border:1px solid rgba(233,217,202,0.28); border-radius:12px;">
            ${pts}
            <circle cx="${cx}" cy="${cy}" r="10" fill="#F4721E" />
            <rect x="${cx - 72}" y="${cy + 13}" width="144" height="16" rx="4" fill="rgba(0,10,23,0.85)" />
            <text x="${cx}" y="${cy + 24}" font-size="9.5" text-anchor="middle" fill="#E9D9CA" font-weight="800">🚉 ${p.destCity} Junction</text>
        </svg>
    `;
}

function togglePlaceInItinerary(name) {
    if (customItinerarySelectedPlaces.has(name)) {
        customItinerarySelectedPlaces.delete(name);
    } else {
        customItinerarySelectedPlaces.add(name);
    }
    if (activeVacationPlan) {
        renderVacationPlan(document.getElementById('vacation-plan-container'), activeVacationPlan);
    }
}

async function bookHotelRoomUi(hotelName, roomType, city, nights, fare) {
    const pax = prompt(`Primary Guest Name for ${hotelName} (${nights} nights):`, 'Priya Nair');
    if (!pax || !pax.trim()) return;
    const res = await fetch('/api/vacation/book-room', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ hotelName, roomType, city, nights, fare, checkInDate: document.getElementById('travel-date')?.value || '', passengerName: pax.trim() })
    });
    const json = await res.json();
    if (json.success) {
        showToast(`✅ ${json.message} (₹${fare.toFixed(2)})`, 'success');
        loadMultiModalHistoryUi();
    } else {
        showToast(json.message || 'Hotel booking failed', 'error');
    }
}

function printVacationDossier() {
    window.print();
}

// -------------------------------------------------------------
// 9. MULTI-MODAL BOOKINGS HISTORY
// -------------------------------------------------------------
async function loadMultiModalHistoryUi() {
    const area = document.getElementById('multimodal-history-area');
    if (!area) return;
    try {
        const res = await fetch('/api/multimodal/bookings');
        const json = await res.json();
        const rows = json.data || [];
        if (rows.length === 0) {
            area.innerHTML = '';
            return;
        }
        area.innerHTML = `
            <h4 style="color:#E9D9CA; margin-bottom:8px;">🌐 Multi-Modal &amp; Vacation Reservations (Flights / Buses / Metro / Cabs / Hotels)</h4>
            <table class="ers-table">
                <thead>
                    <tr>
                        <th>Ref</th>
                        <th>Mode</th>
                        <th>Details</th>
                        <th>Route / City</th>
                        <th>Traveller</th>
                        <th>Fare</th>
                        <th>Status</th>
                    </tr>
                </thead>
                <tbody>
                    ${rows.map(b => `
                        <tr>
                            <td><code>${b.bookingRef}</code></td>
                            <td><span class="occupancy-pill">${b.mode}</span></td>
                            <td>${b.title}</td>
                            <td>${b.source || '-'} ➔ ${b.destination || '-'}</td>
                            <td>${b.passengerName}</td>
                            <td>₹${Number(b.fare).toFixed(2)}</td>
                            <td><span class="avail-status-pill available">${b.status}</span></td>
                        </tr>
                    `).join('')}
                </tbody>
            </table>
        `;
    } catch (ignored) {}
}
