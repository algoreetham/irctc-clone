/**
 * IRCTC Next Generation e-Ticketing System - Official Frontend Application
 * High-Fidelity IRCTC Clone with Local AI Concurrent Swarm & Ask DISHA 2.0
 * Course Code: E1CSA25306 (Alliance University)
 */

let allDemoTrains = [];
let allBookingsCache = [];
let activeHistoryFilter = 'ALL';
let activeTrainNumber = 'DEMO101';
let activeTicketClass = 'GENERAL';
let aiFeedLastId = 0;
let aiPollingInterval = null;

document.addEventListener('DOMContentLoaded', () => {
    initClock();
    initTabs();
    initDatePicker();
    initSearchForm();
    initBookingForm();
    initPnrForm();
    initSwarmControls();
    initWebAudio();
    initScrollEffects();

    // Initial load
    loadInitialTrains();
    startAiFeedPolling();

    // Keyboard accessibility: close open modals / DISHA dialog with Escape
    document.addEventListener('keydown', (e) => {
        if (e.key === 'Escape') {
            document.querySelectorAll('.modal-overlay:not(.hidden)').forEach(m => m.classList.add('hidden'));
            const dishaDialog = document.getElementById('disha-dialog');
            const dishaTrigger = document.getElementById('disha-trigger');
            if (dishaDialog && !dishaDialog.classList.contains('hidden')) {
                dishaDialog.classList.add('hidden');
                if (dishaTrigger) dishaTrigger.setAttribute('aria-expanded', 'false');
            }
        }
    });

    // Backdrop click dismissal for modal dialogs
    document.querySelectorAll('.modal-overlay').forEach(overlay => {
        overlay.addEventListener('click', (e) => {
            if (e.target === overlay) {
                overlay.classList.add('hidden');
            }
        });
    });
});

// -------------------------------------------------------------
// LIVE IST DIGITAL CLOCK (IRCTC OFFICIAL FORMAT)
// -------------------------------------------------------------
function initClock() {
    function updateClock() {
        const now = new Date();
        const options = { timeZone: 'Asia/Kolkata', day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false };
        const formatter = new Intl.DateTimeFormat('en-GB', options);
        const parts = formatter.formatToParts(now);
        
        let day = '', month = '', year = '', hour = '', min = '', sec = '';
        parts.forEach(p => {
            if (p.type === 'day') day = p.value;
            if (p.type === 'month') month = p.value;
            if (p.type === 'year') year = p.value;
            if (p.type === 'hour') hour = p.value;
            if (p.type === 'minute') min = p.value;
            if (p.type === 'second') sec = p.value;
        });

        const clockEl = document.getElementById('ist-clock');
        if (clockEl) {
            clockEl.textContent = `${day}-${month}-${year} [${hour}:${min}:${sec} IST]`;
        }
    }
    updateClock();
    setInterval(updateClock, 1000);
}

// -------------------------------------------------------------
// NAVIGATION TABS
// -------------------------------------------------------------
function initTabs() {
    const tabButtons = document.querySelectorAll('.nav-item-btn, .tab-btn');
    tabButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            const targetId = btn.getAttribute('data-tab');
            if (targetId) switchTab(targetId);
        });
    });
}

const AI_DEMO_TABS = new Set(['ai-swarm-tab', 'availability-tab', 'wl-tab', 'pnr-tab', 'history-tab', 'oop-tab']);

function openAiLabSection(subTab = 'ai-swarm-tab') {
    switchTab(subTab);
}

function switchTab(tabId) {
    document.querySelectorAll('.nav-item-btn').forEach(b => {
        b.classList.remove('active');
        if (b.hasAttribute('data-tab')) b.setAttribute('aria-selected', 'false');
    });
    document.querySelectorAll('.tab-panel').forEach(p => p.classList.remove('active'));

    const isAiTab = AI_DEMO_TABS.has(tabId);
    const aiLabNav = document.getElementById('ai-lab-nav');
    const aiPill = document.getElementById('ai-live-trigger-btn');
    const dishaTrigger = document.getElementById('disha-trigger');
    const dishaDialog = document.getElementById('disha-dialog');

    if (aiLabNav) aiLabNav.classList.toggle('hidden', !isAiTab);
    if (aiPill) aiPill.classList.toggle('active-ai', isAiTab);
    if (dishaTrigger) dishaTrigger.classList.toggle('hidden', !isAiTab);
    if (!isAiTab && dishaDialog) dishaDialog.classList.add('hidden');

    document.querySelectorAll('.ai-lab-subtabs .chip-btn').forEach(btn => {
        btn.classList.toggle('active', btn.getAttribute('data-ai-tab') === tabId);
    });

    const activeNav = document.querySelector(`.nav-item-btn[data-tab="${tabId}"]`);
    const activePanel = document.getElementById(tabId);

    if (activeNav) {
        activeNav.classList.add('active');
        activeNav.setAttribute('aria-selected', 'true');
    }
    if (activePanel) activePanel.classList.add('active');
    if (tabId === 'search-tab') {
        showSearchSlide();
    } else if (typeof showModeSlide === 'function') {
        if (tabId === 'buses-tab') showModeSlide('buses', 'search');
        else if (tabId === 'flights-tab') showModeSlide('flights', 'search');
        else if (tabId === 'metro-tab') showModeSlide('metro', 'search');
        else if (tabId === 'cabs-tab') showModeSlide('cabs', 'search');
        else if (tabId === 'vacation-tab') showModeSlide('vacation', 'search');
    }

    // Trigger tab-specific loaders (only AI Demo & ledger tabs auto-load)
    if (tabId === 'availability-tab') {
        loadAvailabilityGrid();
    } else if (tabId === 'wl-tab') {
        loadWaitingListTab();
    } else if (tabId === 'history-tab') {
        loadBookingHistory();
        if (typeof loadMultiModalHistoryUi === 'function') loadMultiModalHistoryUi();
    }
}

// -------------------------------------------------------------
// SEARCH & TRAIN CARDS
// -------------------------------------------------------------
function initDatePicker() {
    const dateInput = document.getElementById('travel-date');
    if (dateInput) {
        const today = new Date().toISOString().split('T')[0];
        dateInput.value = today;
        dateInput.min = today;
    }
}

function setStation(type, name) {
    if (type === 'source') {
        document.getElementById('source-input').value = name;
    } else {
        document.getElementById('dest-input').value = name;
    }
}

function swapStations() {
    const src = document.getElementById('source-input');
    const dst = document.getElementById('dest-input');
    const tmp = src.value;
    src.value = dst.value;
    dst.value = tmp;
}

function initSearchForm() {
    const form = document.getElementById('search-form');
    if (form) {
        form.addEventListener('submit', (e) => {
            e.preventDefault();
            const src = document.getElementById('source-input').value.trim();
            const dst = document.getElementById('dest-input').value.trim();
            const preferredClass = document.getElementById('class-filter').value;
            searchTrains(src, dst, preferredClass);
        });
    }

    const stationInput = document.getElementById('station-stop-input');
    if (stationInput) {
        stationInput.addEventListener('keydown', (e) => {
            if (e.key === 'Enter') {
                e.preventDefault();
                searchTrainsByStation();
            }
        });
    }
}

async function searchTrainsByStation(presetQuery) {
    const input = document.getElementById('station-stop-input');
    const query = (presetQuery !== undefined ? presetQuery : (input ? input.value : '')).trim();
    if (!query) {
        showToast('Enter a station code or name (e.g. KPD or Mandya).', 'error');
        return;
    }
    if (input && presetQuery !== undefined) {
        input.value = presetQuery;
    }

    const resultsContainer = document.getElementById('train-results');
    const countBadge = document.getElementById('results-count');
    const heading = document.getElementById('results-heading');
    resultsContainer.innerHTML = '<div style="padding:20px; text-align:center; color:#666;">Checking station timetables...</div>';

    try {
        const res = await fetch(`/api/trains/station?q=${encodeURIComponent(query)}`);
        const json = await res.json();
        if (json.success && json.data) {
            const trains = json.data;
            heading.textContent = `TRAINS HALTING AT: ${query.toUpperCase()}`;
            countBadge.textContent = `${trains.length} Train(s) Found`;
            if (trains.length === 0) {
                resultsContainer.innerHTML = `
                    <div class="glass-card" style="text-align:center;">
                        <h4 style="color:#fff; margin-bottom:6px;">No scheduled halts matched "${query}"</h4>
                        <p style="color:var(--text-muted); font-size:13px;">Try codes like <strong>KPD</strong>, <strong>MYA</strong>, <strong>BWT</strong>, or <strong>BZA</strong>.</p>
                    </div>`;
                return;
            }
            resultsContainer.innerHTML = '';
            trains.forEach(t => resultsContainer.appendChild(createIrctcTrainCard(t)));
        } else {
            resultsContainer.innerHTML = `<div style="background:#fff; padding:20px; border-radius:6px; color:#d32f2f;">${json.message || 'Station lookup failed.'}</div>`;
        }
    } catch (err) {
        resultsContainer.innerHTML = `<div style="background:#fff; padding:20px; border-radius:6px; color:#d32f2f;">Failed to query station halts: ${err.message}</div>`;
    }
}

function showSearchSlide() {
    const searchSlide = document.getElementById('trains-search-slide');
    const resultsSlide = document.getElementById('trains-results-slide');
    if (searchSlide) searchSlide.classList.remove('hidden');
    if (resultsSlide) resultsSlide.classList.add('hidden');
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

function showResultsSlide() {
    const searchSlide = document.getElementById('trains-search-slide');
    const resultsSlide = document.getElementById('trains-results-slide');
    if (searchSlide) searchSlide.classList.add('hidden');
    if (resultsSlide) {
        resultsSlide.classList.remove('hidden');
        resultsSlide.querySelectorAll('.reveal-on-scroll').forEach(el => el.classList.add('is-visible'));
    }
    window.scrollTo({ top: 0, behavior: 'smooth' });
}

async function loadInitialTrains() {
    try {
        const res = await fetch('/api/trains');
        const json = await res.json();
        if (json.success && json.data) {
            allDemoTrains = json.data;
        }
    } catch (err) {
        showToast('Error loading trains from server: ' + err.message, 'error');
    }
}

async function searchTrains(source, dest, preferredClass = 'ALL') {
    showResultsSlide();
    if (typeof searchNetworkTrains === 'function') {
        return searchNetworkTrains(source, dest, preferredClass, 'ALL');
    }
    const resultsContainer = document.getElementById('train-results');
    const countBadge = document.getElementById('results-count');
    const heading = document.getElementById('results-heading');

    resultsContainer.innerHTML = '<div style="padding:20px; text-align:center; color:#666;">Searching Indian Railways timetable...</div>';

    try {
        const url = `/api/trains/search?source=${encodeURIComponent(source)}&destination=${encodeURIComponent(dest)}`;
        const res = await fetch(url);
        const json = await res.json();

        if (json.success && json.data) {
            let trains = json.data;
            if (preferredClass !== 'ALL') {
                trains = trains.filter(t => t.availableSeats > 0);
            }

            heading.textContent = `${source.toUpperCase()} ➔ ${dest.toUpperCase()}`;
            countBadge.textContent = `${trains.length} Train(s) Found`;

            if (trains.length === 0) {
                resultsContainer.innerHTML = `
                    <div style="background:#fff; border:1px solid #dcdfe6; border-radius:6px; padding:32px; text-align:center;">
                        <h4 style="color:#E9D9CA; margin-bottom:8px;">No direct trains found between ${source} and ${dest}</h4>
                        <p style="color:#666; font-size:13px;">Try popular routes: <strong>Bengaluru ➔ Chennai</strong>, <strong>Bengaluru ➔ Mysuru</strong>, or <strong>Chennai ➔ Hyderabad</strong>.</p>
                        <button class="btn-search-irctc" style="margin:16px auto 0 auto; padding:8px 16px; font-size:13px;" onclick="setStation('source','Bengaluru'); setStation('dest','Chennai'); searchTrains('Bengaluru','Chennai');">Load Bengaluru ➔ Chennai Trains</button>
                    </div>`;
                return;
            }

            resultsContainer.innerHTML = '';
            trains.forEach(t => {
                resultsContainer.appendChild(createIrctcTrainCard(t));
            });
        } else {
            resultsContainer.innerHTML = `<div style="background:#fff; padding:20px; border-radius:6px; color:#d32f2f;">${json.message || 'Error occurred.'}</div>`;
        }
    } catch (err) {
        resultsContainer.innerHTML = `<div style="background:#fff; padding:20px; border-radius:6px; color:#d32f2f;">Failed to search trains: ${err.message}</div>`;
    }
}

async function filterTrainsByType(trainType, btn) {
    document.querySelectorAll('.train-type-filter-bar .chip-btn').forEach(b => b.classList.remove('active'));
    if (btn) btn.classList.add('active');

    const src = document.getElementById('source-input')?.value.trim() || 'Bengaluru';
    const dst = document.getElementById('dest-input')?.value.trim() || 'Chennai';
    const prefClass = document.getElementById('class-filter')?.value || 'ALL';
    if (typeof searchNetworkTrains === 'function') {
        searchNetworkTrains(src, dst, prefClass, trainType || 'ALL');
        return;
    }

    if (trainType === 'ALL') {
        searchTrains(src, dst, prefClass);
        return;
    }

    const resultsContainer = document.getElementById('train-results');
    const countBadge = document.getElementById('results-count');
    const heading = document.getElementById('results-heading');
    if (resultsContainer) {
        resultsContainer.innerHTML = '<div style="padding:20px; text-align:center; color:#666;">Filtering trains by category...</div>';
    }

    try {
        const res = await fetch(`/api/trains?type=${encodeURIComponent(trainType)}`);
        const json = await res.json();
        if (json.success && json.data) {
            const trains = json.data;
            if (heading) heading.textContent = `${trainType.replace('_', ' ')} NETWORK SERVICES`;
            if (countBadge) countBadge.textContent = `${trains.length} Train(s) Found`;
            if (trains.length === 0) {
                resultsContainer.innerHTML = `<div style="background:#fff; border:1px solid #dcdfe6; border-radius:6px; padding:24px; text-align:center;">No trains found for category ${trainType}.</div>`;
                return;
            }
            resultsContainer.innerHTML = '';
            trains.forEach(t => resultsContainer.appendChild(createIrctcTrainCard(t)));
        }
    } catch (err) {
        if (resultsContainer) {
            resultsContainer.innerHTML = `<div style="background:#fff; padding:20px; border-radius:6px; color:#d32f2f;">Filter failed: ${err.message}</div>`;
        }
    }
}

function createIrctcTrainCard(train) {
    const card = document.createElement('div');
    card.className = 'irctc-train-card';
    card.id = `train-card-${train.number}`;

    const baseFare = train.baseFare;
    const generalFare = baseFare.toFixed(2);
    const sleeperFare = (baseFare * 1.5).toFixed(2);
    const acFare = (baseFare * 2.5).toFixed(2);
    const ccFare = (baseFare * 1.8).toFixed(2);
    const ecFare = (baseFare * 3.2).toFixed(2);

    const isChairCarTrain = train.trainType === 'VANDE_BHARAT' || train.trainType === 'SHATABDI';
    const typeBadge = train.trainTypeBadge || '🚆';
    const typeLabel = (train.trainTypeDisplay || 'DAILY EXPRESS').toUpperCase();
    const defaultClass = isChairCarTrain ? 'CHAIR_CAR' : 'GENERAL';
    const occupancyPct = typeof train.occupancyPercent === 'number'
        ? train.occupancyPercent
        : Math.round((1 - (train.availableSeats / (train.totalSeats || 1))) * 100);

    const isAvailable = train.availableSeats > 0;
    const availLabel = isAvailable
        ? `AVAILABLE-${String(train.availableSeats).padStart(4, '0')}`
        : `WL (Waiting List)`;
    const availClass = isAvailable ? 'available' : 'waiting';

    const classCardsHtml = isChairCarTrain
        ? `
            <div class="class-card selected" role="button" tabindex="0" aria-label="Select AC Chair Car at ₹${ccFare}" onclick="selectClassCard('${train.number}', 'CHAIR_CAR', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">CC (Chair Car)</span>
                    <span class="class-fare">₹${ccFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-cc">
                    ${availLabel}
                </div>
            </div>
            <div class="class-card" role="button" tabindex="0" aria-label="Select Executive Chair Car at ₹${ecFare}" onclick="selectClassCard('${train.number}', 'EXECUTIVE_CHAIR_CAR', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">EC (Executive)</span>
                    <span class="class-fare">₹${ecFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-ec">
                    ${availLabel}
                </div>
            </div>
            <div class="class-card" role="button" tabindex="0" aria-label="Select Second Sitting General at ₹${generalFare}" onclick="selectClassCard('${train.number}', 'GENERAL', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">2S (General)</span>
                    <span class="class-fare">₹${generalFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-general">
                    ${availLabel}
                </div>
            </div>
        `
        : `
            <div class="class-card selected" role="button" tabindex="0" aria-label="Select Second Sitting General at ₹${generalFare}" onclick="selectClassCard('${train.number}', 'GENERAL', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">2S (General)</span>
                    <span class="class-fare">₹${generalFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-general">
                    ${availLabel}
                </div>
            </div>
            <div class="class-card" role="button" tabindex="0" aria-label="Select Sleeper at ₹${sleeperFare}" onclick="selectClassCard('${train.number}', 'SLEEPER', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">SL (Sleeper)</span>
                    <span class="class-fare">₹${sleeperFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-sleeper">
                    ${availLabel}
                </div>
            </div>
            <div class="class-card" role="button" tabindex="0" aria-label="Select AC 3 Tier at ₹${acFare}" onclick="selectClassCard('${train.number}', 'AC', this)" onkeydown="if(event.key==='Enter'||event.key===' '){event.preventDefault();this.click();}">
                <div class="class-top-meta">
                    <span class="class-code">3A (AC 3 Tier)</span>
                    <span class="class-fare">₹${acFare}</span>
                </div>
                <div class="avail-status-pill ${availClass}" id="avail-${train.number}-ac">
                    ${availLabel}
                </div>
            </div>
        `;

    card.innerHTML = `
        <div class="train-header-row">
            <div class="train-title-area">
                <span class="train-name-tag">${train.number} | ${train.name.toUpperCase()}</span>
                <span class="train-type-badge ${train.trainType === 'VANDE_BHARAT' ? 'vb' : ''}">${typeBadge} ${typeLabel}</span>
                <span class="occupancy-pill ${occupancyPct >= 80 ? 'high' : ''}" id="occ-${train.number}">${occupancyPct}% Occupied</span>
            </div>
            <div class="runs-on-days">
                <span>Runs On:</span>
                <span class="day active">M</span>
                <span class="day active">T</span>
                <span class="day active">W</span>
                <span class="day active">T</span>
                <span class="day active">F</span>
                <span class="day active">S</span>
                <span class="day active">S</span>
            </div>
        </div>

        <div class="train-schedule-row">
            <div class="sched-col">
                <span class="time-val">${train.departureTime}</span>
                <span class="station-val">${train.source.toUpperCase()}</span>
            </div>
            <div class="sched-col center">
                <span class="duration-line">⏱️ ~04:30 hrs</span>
                <div class="track-line"></div>
                <span style="font-size:11px; color:#888;">Direct Service</span>
            </div>
            <div class="sched-col right">
                <span class="time-val">${train.arrivalTime}</span>
                <span class="station-val">${train.destination.toUpperCase()}</span>
            </div>
        </div>

        <div class="class-boxes-row">
            ${classCardsHtml}

            <div class="card-actions-row">
                <button type="button" class="btn-book-class" onclick="openBookingModal('${train.number}', '${defaultClass}')">Book Now ↗</button>
                <button type="button" class="btn-card-schedule" title="Select Specific Seats like Movie Booking" onclick="openCoachLayoutModal('${train.number}')">🎟️ Select Seats</button>
                <button type="button" class="btn-card-schedule" title="View Train Route & Live Status" onclick="openScheduleModal('${train.number}')">🗺️ Route &amp; Live</button>
            </div>
        </div>
    `;

    return card;
}

function selectClassCard(trainNumber, ticketClass, element) {
    const parent = element.closest('.class-boxes-row');
    if (parent) {
        parent.querySelectorAll('.class-card').forEach(c => c.classList.remove('selected'));
        element.classList.add('selected');
        const bookBtn = parent.querySelector('.btn-book-class');
        if (bookBtn) {
            bookBtn.onclick = () => openBookingModal(trainNumber, ticketClass);
        }
    }
}

// -------------------------------------------------------------
// LOCAL AI PASSENGER SWARM & LIVE FEED
// -------------------------------------------------------------
function initSwarmControls() {
    const rushBtn = document.getElementById('trigger-rush-btn');
    if (rushBtn) {
        rushBtn.addEventListener('click', () => {
            const trainSelect = document.getElementById('rush-train-select');
            const targetTrain = trainSelect ? trainSelect.value : 'DEMO101';
            triggerTatkalRushOnTrain(targetTrain);
        });
    }

    const modeButtons = document.querySelectorAll('.swarm-mode-btn');
    modeButtons.forEach(btn => {
        btn.addEventListener('click', () => {
            const mode = btn.getAttribute('data-mode');
            setSwarmMode(mode);
            modeButtons.forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
        });
    });
}

async function triggerTatkalRushOnTrain(trainNumber) {
    const train = allDemoTrains.find(t => t.number.toUpperCase() === trainNumber.toUpperCase());
    const available = (train && train.availableSeats > 0) ? train.availableSeats : (train ? train.totalSeats : 40);
    // User specification: strictly >15 bots, exactly half of seats (e.g. 40 seats -> 20 bots)
    const halfSeats = Math.ceil(available / 2);
    const botCount = Math.max(16, halfSeats);

    // Audio SFX
    playAudioTone('tatkalRush');

    showToast(`⚡ 10:00 AM Tatkal Rush: Dispatched ${botCount} AI passengers on Tatkal Quota (50% capacity, min >15)!`, 'info');

    // High concurrency visual pulse
    const card = document.getElementById(`train-card-${trainNumber}`);
    if (card) {
        card.classList.add('tatkal-pulsing');
        setTimeout(() => card.classList.remove('tatkal-pulsing'), 3500);
    }

    try {
        const res = await fetch(`/api/ai/rush?trainNumber=${encodeURIComponent(trainNumber)}&count=${botCount}`, {
            method: 'POST'
        });
        const json = await res.json();
        if (json.success) {
            pollAiFeedOnce();
            // Rapid polling for 3 seconds to animate dynamic seat drops
            let rapidTicks = 0;
            const rapidPoll = setInterval(() => {
                pollAiFeedOnce();
                refreshActiveTrainAvailability();
                rapidTicks++;
                if (rapidTicks >= 6) clearInterval(rapidPoll);
            }, 500);
        }
    } catch (err) {
        showToast('Error triggering Tatkal rush: ' + err.message, 'error');
    }
}

async function setSwarmMode(mode) {
    try {
        const res = await fetch(`/api/ai/toggle?mode=${encodeURIComponent(mode)}`, { method: 'POST' });
        const json = await res.json();
        if (json.success) {
            showToast(`AI Passenger Swarm mode set to ${mode}`, 'info');
            const statusBadge = document.getElementById('swarm-header-status');
            if (statusBadge) {
                statusBadge.textContent = mode === 'OFF' ? 'AI Swarm Paused' : `AI Swarm Active (${mode})`;
            }
        }
    } catch (err) {
        console.error('Error toggling swarm mode:', err);
    }
}

function startAiFeedPolling() {
    if (aiPollingInterval) clearInterval(aiPollingInterval);
    pollAiFeedOnce();
    aiPollingInterval = setInterval(pollAiFeedOnce, 1800);
}

async function pollAiFeedOnce() {
    try {
        const res = await fetch('/api/ai/feed?limit=25');
        const json = await res.json();
        if (json.success && json.data) {
            renderAiFeed(json.data);
            updateLiveSeatCounters(json.data);
        }
    } catch (err) {
        // Silent catch for background polling
    }
}

function renderAiFeed(events) {
    const feedBox = document.getElementById('ai-live-feed');
    if (!feedBox) return;

    if (!events || events.length === 0) {
        feedBox.innerHTML = '<div style="color:#78909c; text-align:center; padding:20px;">Waiting for AI passenger activity...</div>';
        return;
    }

    feedBox.innerHTML = '';
    events.forEach(e => {
        const item = document.createElement('div');
        let typeClass = 'confirmed';
        if (e.eventType === 'WAITING_LIST') typeClass = 'waiting';
        else if (e.eventType === 'CANCELLED') typeClass = 'cancelled';
        else if (e.eventType === 'TATKAL_RUSH_START') typeClass = 'rush';

        const isTatkal = e.isTatkal || e.quota === 'TATKAL' || e.eventType === 'TATKAL_RUSH_START';
        const tatkalBadge = isTatkal 
            ? '<span style="background:#e65100; color:#fff; font-size:9.5px; padding:1px 6px; border-radius:3px; font-weight:800; margin-right:4px;">⚡ TATKAL</span>' 
            : '';

        item.className = `feed-item ${typeClass}`;
        item.innerHTML = `
            <span class="feed-time">[${e.timestamp}]</span>
            ${tatkalBadge}
            <span class="feed-bot">🤖 ${e.botName}</span>
            <span style="color:#90caf9;">(${e.trainNumber})</span>:
            <span>${e.detail}</span>
        `;
        feedBox.appendChild(item);
    });
}

function updateLiveSeatCounters(events) {
    // If recent bookings exist, refresh the active search view
    const latestEvent = events && events.length > 0 ? events[0] : null;
    if (latestEvent && latestEvent.id !== aiFeedLastId) {
        aiFeedLastId = latestEvent.id;
        refreshActiveTrainAvailability();
    }
}

async function refreshActiveTrainAvailability() {
    try {
        const res = await fetch('/api/trains');
        const json = await res.json();
        if (json.success && json.data) {
            allDemoTrains = json.data;
            const quotaSelect = document.getElementById('quota-select');
            const isTatkalSearch = quotaSelect && (quotaSelect.value === 'TATKAL' || quotaSelect.value === 'PREMIUM_TATKAL');

            allDemoTrains.forEach(t => {
                const card = document.getElementById(`train-card-${t.number}`);
                if (card) {
                    const isAvail = t.availableSeats > 0;
                    const text = isAvail 
                        ? `AVAILABLE-${String(t.availableSeats).padStart(4, '0')}` 
                        : (isTatkalSearch ? `TQWL (Tatkal Waiting List)` : `WL (Waiting List)`);
                    const pillClass = isAvail ? 'available' : 'waiting';

                    ['general', 'sleeper', 'ac', 'cc', 'ec'].forEach(cls => {
                        const pill = document.getElementById(`avail-${t.number}-${cls}`);
                        if (pill) {
                            pill.textContent = text;
                            pill.className = `avail-status-pill ${pillClass}`;
                        }
                    });

                    const occEl = document.getElementById(`occ-${t.number}`);
                    if (occEl) {
                        const occ = typeof t.occupancyPercent === 'number'
                            ? t.occupancyPercent
                            : Math.round((1 - (t.availableSeats / (t.totalSeats || 1))) * 100);
                        occEl.textContent = `${occ}% Occupied`;
                        occEl.className = `occupancy-pill ${occ >= 80 ? 'high' : ''}`;
                    }
                }
            });
        }
    } catch (err) {
        console.error('Error refreshing train seats:', err);
    }
}

// -------------------------------------------------------------
// BOOKING MODAL & SUBMISSION
// -------------------------------------------------------------
function handleModalQuotaChange() {
    const quotaSelect = document.getElementById('book-quota');
    const quota = quotaSelect ? quotaSelect.value : 'GENERAL';
    const tatkalBanner = document.getElementById('tatkal-modal-banner');
    const seniorBanner = document.getElementById('senior-discount-banner');
    const divyangBanner = document.getElementById('divyang-discount-banner');
    const divyangRow = document.getElementById('divyang-card-row');
    const udidInput = document.getElementById('book-udid-card');
    const ageInput = document.getElementById('book-passenger-age');
    const age = ageInput ? parseInt(ageInput.value, 10) : 0;

    if (divyangRow) divyangRow.style.display = (quota === 'DIVYANGJAN') ? 'flex' : 'none';
    if (udidInput) udidInput.required = (quota === 'DIVYANGJAN');

    if (quota === 'TATKAL') {
        if (tatkalBanner) tatkalBanner.style.display = 'block';
        if (seniorBanner) seniorBanner.style.display = 'none';
        if (divyangBanner) divyangBanner.style.display = 'none';
    } else if (quota === 'DIVYANGJAN') {
        if (tatkalBanner) tatkalBanner.style.display = 'none';
        if (seniorBanner) seniorBanner.style.display = 'none';
        if (divyangBanner) divyangBanner.style.display = 'block';
    } else if (quota === 'SENIOR_CITIZEN') {
        if (tatkalBanner) tatkalBanner.style.display = 'none';
        if (divyangBanner) divyangBanner.style.display = 'none';
        if (seniorBanner) seniorBanner.style.display = 'block';
        if (ageInput && !ageInput.value) {
            ageInput.value = '60';
        }
    } else {
        if (tatkalBanner) tatkalBanner.style.display = 'none';
        if (divyangBanner) divyangBanner.style.display = 'none';
        if (seniorBanner) seniorBanner.style.display = (age >= 60) ? 'block' : 'none';
    }
    updateModalFarePreview();
}

async function updateModalFarePreview() {
    const previewEl = document.getElementById('modal-fare-preview');
    const trainInput = document.getElementById('book-train-number');
    if (!previewEl || !trainInput || !trainInput.value) return;

    const trainNumber = trainInput.value;
    const ticketClass = document.getElementById('book-ticket-class')?.value || 'GENERAL';
    const quota = document.getElementById('book-quota')?.value || 'GENERAL';
    const ageVal = parseInt(document.getElementById('book-passenger-age')?.value || '30', 10);
    const age = Number.isFinite(ageVal) && ageVal > 0 ? Math.min(120, ageVal) : 30;
    const seatsVal = parseInt(document.getElementById('book-seat-count')?.value || '1', 10);
    const seats = Number.isFinite(seatsVal) && seatsVal > 0 ? seatsVal : 1;
    const rawUdid = document.getElementById('book-udid-card')?.value?.trim() || '';
    const disabilityCard = quota === 'DIVYANGJAN' ? (rawUdid || 'UDID-PREVIEW') : '';

    try {
        let url = `/api/trains/fare?trainNumber=${encodeURIComponent(trainNumber)}&ticketClass=${encodeURIComponent(ticketClass)}&quota=${encodeURIComponent(quota)}&age=${age}&seats=${seats}`;
        if (disabilityCard) {
            url += `&disabilityCard=${encodeURIComponent(disabilityCard)}`;
        }
        const res = await fetch(url);
        const json = await res.json();
        if (json.success && json.data) {
            const d = json.data;
            const tags = [`<span class="fare-preview-tag">Base ₹${(d.baseFare * d.classMultiplier * seats).toFixed(2)}</span>`];
            if (d.quotaSurcharge > 0) tags.push(`<span class="fare-preview-tag warn">Surge +₹${d.quotaSurcharge.toFixed(2)}</span>`);
            if (d.concessionDiscount > 0) tags.push(`<span class="fare-preview-tag savings">Concession -₹${d.concessionDiscount.toFixed(2)}</span>`);
            if (d.cateringCharge > 0) tags.push(`<span class="fare-preview-tag">Catering +₹${d.cateringCharge.toFixed(2)}</span>`);
            if (d.gstAmount > 0) tags.push(`<span class="fare-preview-tag">GST +₹${d.gstAmount.toFixed(2)}</span>`);
            const perSeatNote = seats > 1 ? ` (₹${(d.totalFare / seats).toFixed(2)}/seat)` : '';
            previewEl.innerHTML = `
                <div class="fare-preview-grid">
                    <div class="fare-preview-tags">${tags.join('')}</div>
                    <span class="fare-preview-total">Est. Total: ₹${d.totalFare.toFixed(2)}${perSeatNote}</span>
                </div>
            `;
        }
    } catch (err) {
        previewEl.innerHTML = '<span style="font-size:12px; color:var(--text-muted);">Live fare preview unavailable offline — final fare calculated at checkout.</span>';
    }
    const matrixEl = document.getElementById('modal-fare-matrix');
    if (matrixEl && !matrixEl.classList.contains('hidden')) {
        loadBookingFareMatrix();
    }
}

async function toggleBookingFareMatrix() {
    const matrixEl = document.getElementById('modal-fare-matrix');
    const toggleBtn = document.getElementById('btn-compare-fare-matrix');
    if (!matrixEl || !toggleBtn) return;

    const nowHidden = matrixEl.classList.toggle('hidden');
    toggleBtn.setAttribute('aria-expanded', String(!nowHidden));
    toggleBtn.textContent = nowHidden ? '⚖️ Compare All Classes' : '⚖️ Hide Class Matrix';
    if (!nowHidden) {
        await loadBookingFareMatrix();
    }
}

async function loadBookingFareMatrix() {
    const matrixEl = document.getElementById('modal-fare-matrix');
    const trainInput = document.getElementById('book-train-number');
    if (!matrixEl || !trainInput || !trainInput.value) return;

    const trainNumber = trainInput.value;
    const activeClass = document.getElementById('book-ticket-class')?.value || 'GENERAL';
    const quota = document.getElementById('book-quota')?.value || 'GENERAL';
    const ageVal = parseInt(document.getElementById('book-passenger-age')?.value || '30', 10);
    const age = Number.isFinite(ageVal) && ageVal > 0 ? Math.min(120, ageVal) : 30;
    const seatsVal = parseInt(document.getElementById('book-seat-count')?.value || '1', 10);
    const seats = Number.isFinite(seatsVal) && seatsVal > 0 ? seatsVal : 1;
    const rawUdid = document.getElementById('book-udid-card')?.value?.trim() || '';
    const disabilityCard = quota === 'DIVYANGJAN' ? (rawUdid || 'UDID-PREVIEW') : '';

    matrixEl.innerHTML = '<span style="font-size:11.5px; color:var(--text-muted);">Loading class fares...</span>';
    try {
        let url = `/api/trains/${encodeURIComponent(trainNumber)}/fare-matrix?quota=${encodeURIComponent(quota)}&age=${age}&seats=${seats}`;
        if (disabilityCard) url += `&disabilityCard=${encodeURIComponent(disabilityCard)}`;
        const res = await fetch(url);
        const json = await res.json();
        const classes = (json.success && json.data && Array.isArray(json.data.classes)) ? json.data.classes : [];
        if (classes.length === 0) {
            matrixEl.innerHTML = '<span style="font-size:11.5px; color:var(--text-muted);">Class comparison unavailable.</span>';
            return;
        }
        matrixEl.innerHTML = classes.map(entry => {
            const isSelected = entry.ticketClass === activeClass;
            const total = entry.breakdown && typeof entry.breakdown.totalFare === 'number'
                ? entry.breakdown.totalFare.toFixed(2)
                : '--';
            return `<button type="button" class="fare-matrix-card ${isSelected ? 'active' : ''}" onclick="selectClassFromFareMatrix('${escapeHtmlText(entry.ticketClass)}')">
                <span>${escapeHtmlText(entry.shortCode)} &bull; ${entry.acClass ? 'AC' : 'Non-AC'}</span>
                <strong>₹${total}</strong>
            </button>`;
        }).join('');
    } catch (err) {
        matrixEl.innerHTML = '<span style="font-size:11.5px; color:var(--text-muted);">Unable to load class comparison.</span>';
    }
}

function selectClassFromFareMatrix(ticketClass) {
    const clsSelect = document.getElementById('book-ticket-class');
    if (clsSelect && ticketClass) {
        clsSelect.value = ticketClass;
        updateModalFarePreview();
    }
}

function initBookingForm() {
    const form = document.getElementById('booking-form');
    if (!form) return;

    const ageInput = document.getElementById('book-passenger-age');
    if (ageInput) {
        ageInput.addEventListener('input', () => {
            handleModalQuotaChange();
        });
    }

    const seatsInput = document.getElementById('book-seat-count');
    if (seatsInput) {
        seatsInput.addEventListener('input', () => {
            updateModalFarePreview();
        });
    }

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const trainNumber = document.getElementById('book-train-number').value;
        const passengerName = document.getElementById('book-passenger-name').value.trim();
        const passengerAge = parseInt(document.getElementById('book-passenger-age').value, 10);
        const seatCount = parseInt(document.getElementById('book-seat-count').value, 10);
        const ticketClass = document.getElementById('book-ticket-class').value;
        const quota = document.getElementById('book-quota') ? document.getElementById('book-quota').value : 'GENERAL';
        const disabilityCard = document.getElementById('book-udid-card') ? document.getElementById('book-udid-card').value.trim() : '';
        const simulateFailure = document.getElementById('book-fail-payment').checked;

        const preferredSeats = document.getElementById('book-preferred-seats') ? document.getElementById('book-preferred-seats').value.trim() : '';

        const payload = {
            trainNumber,
            passengerName,
            passengerAge,
            seatCount,
            ticketClass,
            quota,
            disabilityCard: quota === 'DIVYANGJAN' ? disabilityCard : '',
            preferredSeats,
            simulateFailure
        };

        const submitBtn = document.getElementById('btn-submit-booking');
        submitBtn.disabled = true;
        submitBtn.textContent = 'Processing Payment...';

        try {
            const res = await fetch('/api/bookings', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const json = await res.json();

            if (json.success && json.data) {
                closeModal('booking-modal');
                showToast(json.message, 'success');
                displayErsTicket(json.data);
                refreshActiveTrainAvailability();
                pollAiFeedOnce();
            } else {
                showToast(json.message || 'Booking failed.', 'error');
            }
        } catch (err) {
            showToast('Network error during booking: ' + err.message, 'error');
        } finally {
            submitBtn.disabled = false;
            submitBtn.textContent = 'Confirm Trial Booking ↗';
        }
    });
}

function openSeatPickerFromBookingModal() {
    const trainNumber = document.getElementById('book-train-number')?.value;
    const ticketClass = document.getElementById('book-ticket-class')?.value || 'GENERAL';
    const classMap = {
        FIRST_AC: '1A', SECOND_AC: '2A', AC: '3A', THIRD_ECONOMY: '3E',
        SLEEPER: 'SL', CHAIR_CAR: 'CC', EXECUTIVE_CHAIR_CAR: 'EC', GENERAL: '2S'
    };
    closeModal('booking-modal');
    if (trainNumber && typeof openCoachLayoutModal === 'function') {
        openCoachLayoutModal(trainNumber, classMap[ticketClass] || '3A');
    }
}

function openBookingModal(trainNumber, ticketClass = 'GENERAL', preselectedSeatsCsv = '') {
    const modal = document.getElementById('booking-modal');
    if (!modal) return;

    activeTrainNumber = trainNumber;
    activeTicketClass = ticketClass;

    const train = allDemoTrains.find(t => t.number.toUpperCase() === trainNumber.toUpperCase());
    const titleEl = document.getElementById('modal-train-info');
    if (titleEl && train) {
        titleEl.textContent = `${train.number} - ${train.name} (${train.source} ➔ ${train.destination})`;
    } else if (titleEl) {
        titleEl.textContent = `Train ${trainNumber}`;
    }

    document.getElementById('book-train-number').value = trainNumber;
    document.getElementById('book-ticket-class').value = ticketClass;
    const matrixEl = document.getElementById('modal-fare-matrix');
    const matrixToggleBtn = document.getElementById('btn-compare-fare-matrix');
    if (matrixEl) {
        matrixEl.classList.add('hidden');
        matrixEl.innerHTML = '';
    }
    if (matrixToggleBtn) {
        matrixToggleBtn.setAttribute('aria-expanded', 'false');
        matrixToggleBtn.textContent = '⚖️ Compare All Classes';
    }
    document.getElementById('book-passenger-name').value = '';
    document.getElementById('book-passenger-age').value = '';

    const seatsList = (preselectedSeatsCsv || '').split(',').map(s => s.trim()).filter(Boolean);
    document.getElementById('book-seat-count').value = seatsList.length > 0 ? String(seatsList.length) : '1';
    const prefInput = document.getElementById('book-preferred-seats');
    const prefLabel = document.getElementById('book-selected-seats-label');
    if (prefInput) prefInput.value = seatsList.join(', ');
    if (prefLabel) {
        prefLabel.textContent = seatsList.length > 0
            ? `${seatsList.length} Seat(s): ${seatsList.join(', ')}`
            : 'Auto-assign best available berths (or tap Pick Seats)';
    }

    const udidInput = document.getElementById('book-udid-card');
    if (udidInput) udidInput.value = '';
    document.getElementById('book-fail-payment').checked = false;

    // Sync search quota preference
    const searchQuota = document.getElementById('quota-select');
    const modalQuota = document.getElementById('book-quota');
    if (searchQuota && modalQuota) {
        if (searchQuota.value === 'TATKAL' || searchQuota.value === 'PREMIUM_TATKAL') {
            modalQuota.value = 'TATKAL';
        } else if (searchQuota.value === 'DIVYANGJAN') {
            modalQuota.value = 'DIVYANGJAN';
        } else if (searchQuota.value === 'SR_CITIZEN' || searchQuota.value === 'SENIOR_CITIZEN') {
            modalQuota.value = 'SENIOR_CITIZEN';
        } else {
            modalQuota.value = 'GENERAL';
        }
    }
    handleModalQuotaChange();

    modal.classList.remove('hidden');
    const nameInput = document.getElementById('book-passenger-name');
    if (nameInput) setTimeout(() => nameInput.focus(), 60);
}

function closeModal(modalId) {
    const modal = document.getElementById(modalId);
    if (modal) modal.classList.add('hidden');
}

// -------------------------------------------------------------
// TRAIN SCHEDULE & LIVE RUNNING STATUS MODAL
// -------------------------------------------------------------
function escapeHtmlText(str) {
    return String(str == null ? '' : str)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;');
}

let activeScheduleTrainNumber = null;

async function openScheduleModal(trainNumber) {
    const modal = document.getElementById('schedule-modal');
    if (!modal) return;
    activeScheduleTrainNumber = trainNumber;

    const titleEl = document.getElementById('schedule-modal-title');
    const subtitleEl = document.getElementById('schedule-modal-subtitle');
    const summaryPillsEl = document.getElementById('schedule-summary-pills');
    const tbody = document.getElementById('schedule-stops-tbody');
    const slider = document.getElementById('schedule-progress-slider');
    const progressVal = document.getElementById('schedule-progress-val');
    const liveBanner = document.getElementById('schedule-live-banner');
    const copyBtn = document.getElementById('schedule-copy-btn');
    const bookBtn = document.getElementById('schedule-book-btn');

    if (copyBtn) {
        copyBtn.textContent = '📋 Copy Route';
        copyBtn.onclick = () => copyScheduleRouteSummary(trainNumber);
    }

    if (bookBtn) {
        bookBtn.onclick = () => {
            closeModal('schedule-modal');
            const trainObj = allDemoTrains.find(t => t.number.toUpperCase() === trainNumber.toUpperCase());
            const isCc = trainObj && (trainObj.trainType === 'VANDE_BHARAT' || trainObj.trainType === 'SHATABDI');
            openBookingModal(trainNumber, isCc ? 'CHAIR_CAR' : 'GENERAL');
        };
    }

    titleEl.textContent = `${trainNumber} - TRAIN TIMETABLE & LIVE STATUS`;
    subtitleEl.textContent = 'Fetching route timetable...';
    if (summaryPillsEl) summaryPillsEl.innerHTML = '';
    tbody.innerHTML = '<tr><td colspan="8" style="text-align:center; padding:16px;">Loading timetable...</td></tr>';
    liveBanner.textContent = 'Fetching live running status...';

    if (slider) {
        slider.value = '45';
        slider.setAttribute('aria-valuenow', '45');
        if (progressVal) progressVal.textContent = '45%';
        const liveFill = document.getElementById('schedule-live-fill');
        if (liveFill) liveFill.style.width = '45%';
        syncSchedulePresetButtons(45);
        slider.oninput = () => {
            slider.setAttribute('aria-valuenow', String(slider.value));
            if (progressVal) progressVal.textContent = `${slider.value}%`;
            if (liveFill) liveFill.style.width = `${slider.value}%`;
            syncSchedulePresetButtons(slider.value);
            highlightScheduleStopAtProgress(slider.value);
            refreshLiveStatus(trainNumber, slider.value);
        };
    }

    modal.classList.remove('hidden');

    try {
        const res = await fetch(`/api/trains/${encodeURIComponent(trainNumber)}/schedule`);
        const json = await res.json();
        if (json.success && json.data) {
            const sched = json.data;
            const stops = sched.stops || [];
            const totalHaltMins = stops.reduce((sum, s) => sum + (Number(s.haltMinutes) || 0), 0);
            const maxDay = stops.reduce((mx, s) => Math.max(mx, Number(s.dayNumber) || 1), 1);

            titleEl.textContent = `${sched.trainNumber} | ${sched.trainName.toUpperCase()}`;
            subtitleEl.textContent = `Total Route Distance: ${sched.totalDistanceKm} km • ${stops.length} Scheduled Stops`;
            if (copyBtn) {
                const firstStop = stops[0];
                const lastStop = stops[stops.length - 1];
                const routeCodes = firstStop && lastStop ? `${firstStop.stationCode} ➔ ${lastStop.stationCode}` : '';
                copyBtn.dataset.summary = `${sched.trainNumber} ${sched.trainName} (${routeCodes}, ${sched.totalDistanceKm} km, ${stops.length} stops)`;
            }
            if (summaryPillsEl) {
                summaryPillsEl.innerHTML = [
                    `<span class="glass-badge">📏 ${sched.totalDistanceKm} km</span>`,
                    `<span class="glass-badge">🚉 ${stops.length} Stops</span>`,
                    `<span class="glass-badge">⏱️ ${totalHaltMins}m Total Halt</span>`,
                    `<span class="glass-badge">📅 ${maxDay} Day${maxDay > 1 ? 's' : ''}</span>`
                ].join('');
            }

            tbody.innerHTML = stops.map((stop, idx) => {
                const roleBadge = idx === 0
                    ? '<span class="schedule-stop-badge origin">ORIGIN</span>'
                    : (idx === stops.length - 1 ? '<span class="schedule-stop-badge terminal">TERMINAL</span>' : '');
                return `
                    <tr data-stop-idx="${idx}">
                        <td>${stop.stopNumber}</td>
                        <td><code>${escapeHtmlText(stop.stationCode)}</code></td>
                        <td><strong>${escapeHtmlText(stop.stationName)}</strong> ${roleBadge}</td>
                        <td>${escapeHtmlText(stop.arrivalTime)}</td>
                        <td>${escapeHtmlText(stop.departureTime)}</td>
                        <td>${stop.haltMinutes > 0 ? stop.haltMinutes + 'm' : '--'}</td>
                        <td>${stop.distanceKm} km</td>
                        <td>Day ${stop.dayNumber}</td>
                    </tr>
                `;
            }).join('');

            highlightScheduleStopAtProgress(slider ? slider.value : 45);
            refreshLiveStatus(trainNumber, slider ? slider.value : 45);
        } else {
            subtitleEl.textContent = 'Timetable unavailable';
            tbody.innerHTML = `<tr><td colspan="8" style="text-align:center; color:#c62828; padding:16px;">${escapeHtmlText(json.message || 'No schedule found for this train.')}</td></tr>`;
            liveBanner.textContent = 'Live status unavailable without scheduled stops.';
        }
    } catch (err) {
        tbody.innerHTML = `<tr><td colspan="8" style="text-align:center; color:#c62828; padding:16px;">Failed to load schedule: ${escapeHtmlText(err.message)}</td></tr>`;
    }
}

async function refreshLiveStatus(trainNumber, progress) {
    const liveBanner = document.getElementById('schedule-live-banner');
    if (!liveBanner) return;

    try {
        const res = await fetch(`/api/trains/${encodeURIComponent(trainNumber)}/live?progress=${encodeURIComponent(progress)}`);
        const json = await res.json();
        if (json.success && json.data) {
            const d = json.data;
            const curBadge = d.currentStop
                ? `<span class="schedule-live-stop-pill">Current: ${escapeHtmlText(d.currentStop.stationCode)} (${escapeHtmlText(d.currentStop.stationName)})</span>`
                : '';
            const nextBadge = d.nextStop
                ? `<span class="schedule-live-stop-pill next">Next: ${escapeHtmlText(d.nextStop.stationCode)} (${escapeHtmlText(d.nextStop.stationName)})</span>`
                : '';
            const totalKm = Number(d.totalDistanceKm) || 0;
            const coveredKm = typeof d.coveredDistanceKm === 'number'
                ? d.coveredDistanceKm
                : (totalKm > 0 ? Math.round((Number(d.progress || 0) / 100) * totalKm) : 0);
            const remainingKm = typeof d.remainingDistanceKm === 'number'
                ? d.remainingDistanceKm
                : Math.max(0, totalKm - coveredKm);
            const distBadge = totalKm > 0
                ? `<span class="schedule-live-stop-pill distance">Covered: ${coveredKm} / ${totalKm} km (${remainingKm} km left)</span>`
                : '';
            liveBanner.innerHTML = `<div>📡 <strong>LIVE STATUS (${d.progress}%):</strong> ${escapeHtmlText(d.status)}</div>`
                + ((curBadge || nextBadge || distBadge) ? `<div style="margin-top:6px; display:flex; flex-wrap:wrap; gap:6px;">${curBadge}${nextBadge}${distBadge}</div>` : '');
            if (d.currentStop && d.currentStop.stopNumber) {
                highlightScheduleStopAtProgress(d.progress, d.currentStop.stopNumber);
            }
        } else {
            liveBanner.textContent = json.message || 'Live status unavailable.';
        }
    } catch (err) {
        liveBanner.textContent = 'Unable to fetch live status.';
    }
}

function syncSchedulePresetButtons(progressPct) {
    const target = Number(progressPct);
    document.querySelectorAll('.schedule-presets-row .chip-btn[data-progress]').forEach(btn => {
        const matches = Number(btn.dataset.progress) === target;
        btn.classList.toggle('active', matches);
        btn.setAttribute('aria-pressed', String(matches));
    });
}

function setScheduleProgressPreset(progressPct) {
    const clamped = Math.max(0, Math.min(100, Number(progressPct) || 0));
    const slider = document.getElementById('schedule-progress-slider');
    const progressVal = document.getElementById('schedule-progress-val');
    const liveFill = document.getElementById('schedule-live-fill');
    if (slider) {
        slider.value = String(clamped);
        slider.setAttribute('aria-valuenow', String(clamped));
    }
    if (progressVal) {
        progressVal.textContent = `${clamped}%`;
    }
    if (liveFill) {
        liveFill.style.width = `${clamped}%`;
    }
    syncSchedulePresetButtons(clamped);
    highlightScheduleStopAtProgress(clamped);
    if (activeScheduleTrainNumber) {
        refreshLiveStatus(activeScheduleTrainNumber, clamped);
    }
}

async function lookupLatestPnr() {
    try {
        const res = await fetch('/api/bookings/stats');
        const json = await res.json();
        const latestPnr = json && json.success && json.data ? json.data.latestPnr : '';
        if (!latestPnr) {
            showToast('No bookings recorded yet. Create a reservation first!', 'info');
            return;
        }
        const input = document.getElementById('pnr-search-input');
        if (input) input.value = latestPnr;
        lookupPnr(latestPnr);
    } catch (err) {
        showToast('Unable to fetch latest PNR right now.', 'error');
    }
}

async function copyScheduleRouteSummary(trainNumber) {
    const copyBtn = document.getElementById('schedule-copy-btn');
    const summary = (copyBtn && copyBtn.dataset.summary) ? copyBtn.dataset.summary : `Train ${trainNumber}`;
    try {
        if (navigator.clipboard && navigator.clipboard.writeText) {
            await navigator.clipboard.writeText(summary);
        }
        if (copyBtn) {
            copyBtn.textContent = '✓ Copied';
            clearTimeout(copyBtn._resetTimer);
            copyBtn._resetTimer = setTimeout(() => {
                copyBtn.textContent = '📋 Copy Route';
            }, 1800);
        }
        showToast(`📋 Copied route: ${summary}`, 'success');
    } catch (err) {
        showToast(summary, 'info');
    }
}

function highlightScheduleStopAtProgress(progress, stopNumber = null) {
    const rows = document.querySelectorAll('#schedule-stops-tbody tr[data-stop-idx]');
    if (!rows.length) return;
    if (stopNumber !== null) {
        const targetIdx = Number(stopNumber) - 1;
        rows.forEach((row, idx) => {
            row.classList.toggle('schedule-row-active', idx === targetIdx);
        });
        return;
    }
    const pct = Math.max(0, Math.min(100, Number(progress) || 0));
    const activeIdx = Math.min(rows.length - 1, Math.round((pct / 100) * (rows.length - 1)));
    rows.forEach((row, idx) => {
        row.classList.toggle('schedule-row-active', idx === activeIdx);
    });
}

// -------------------------------------------------------------
// OFFICIAL IRCTC ELECTRONIC RESERVATION SLIP (ERS)
// -------------------------------------------------------------
function displayErsTicket(booking) {
    const modal = document.getElementById('ers-modal');
    if (!modal) return;

    document.getElementById('ers-pnr').textContent = booking.pnr;
    document.getElementById('ers-status').textContent = booking.statusLabel || booking.status;
    document.getElementById('ers-booking-time').textContent = booking.bookingTime;
    document.getElementById('ers-train').textContent = `${booking.train.number} / ${booking.train.name}`;
    document.getElementById('ers-route').textContent = `${booking.train.source} ➔ ${booking.train.destination}`;
    document.getElementById('ers-times').textContent = `Dep: ${booking.train.departureTime} | Arr: ${booking.train.arrivalTime}`;
    document.getElementById('ers-class').textContent = booking.classDisplayName || booking.ticketClass;
    document.getElementById('ers-seats').textContent = `${booking.seatCount} Seat(s)`;
    document.getElementById('ers-fare').textContent = `₹${booking.fare.toFixed(2)}`;

    const quotaEl = document.getElementById('ers-quota');
    if (quotaEl) quotaEl.textContent = booking.quota || 'GENERAL';

    // Passenger row
    const tbody = document.getElementById('ers-passenger-tbody');
    if (tbody) {
        const isSenior = booking.passenger.isSenior;
        const isDivyang = booking.passenger.isDivyang;
        const isTatkal = booking.quota === 'TATKAL' || booking.isTatkal;
        const berthStatus = booking.status === 'WAITING_LIST'
            ? (isTatkal ? `TQWL-${booking.waitingListNumber}` : `WL-${booking.waitingListNumber}`)
            : (booking.allocatedSeats || (isTatkal ? 'TATKAL CONFIRMED / COACH S1' : 'CONFIRMED / COACH S1'));

        let concessionLabel = 'None';
        if (isTatkal) {
            concessionLabel = '<span style="color:#e65100; font-weight:700;">Tatkal Quota (No Concession)</span>';
        } else if (isDivyang) {
            concessionLabel = `<span style="color:#1b5e20; font-weight:700;">50% Divyangjan (${booking.passenger.disabilityCardNumber || 'UDID'})</span>`;
        } else if (isSenior) {
            concessionLabel = '<span style="color:#4527a0; font-weight:700;">40% Senior Concession</span>';
        }

        tbody.innerHTML = `
            <tr>
                <td>1</td>
                <td><strong>${escapeHtmlText(booking.passenger.name)}</strong></td>
                <td>${booking.passenger.age}</td>
                <td>${escapeHtmlText(booking.passenger.category)}</td>
                <td><span style="color:${booking.status === 'WAITING_LIST' ? '#e65100' : '#0f8a3c'}; font-weight:800;">${escapeHtmlText(berthStatus)}</span></td>
                <td>${isDivyang ? `<span style="color:#1b5e20; font-weight:700;">50% Divyangjan (${escapeHtmlText(booking.passenger.disabilityCardNumber || 'UDID')})</span>` : concessionLabel}</td>
            </tr>
        `;
    }

    const barcodeLbl = document.getElementById('barcode-pnr-label');
    if (barcodeLbl) barcodeLbl.textContent = `${booking.pnr}-IRCTC-AUTHENTIC`;

    playAudioTone('bookingSuccess');
    modal.classList.remove('hidden');
}

function printErsTicket() {
    window.print();
}

async function copyPnrToClipboard(pnr) {
    const clean = (pnr || '').trim();
    if (!clean) return;
    const copyBtn = document.getElementById('ers-copy-pnr-btn');
    try {
        if (navigator.clipboard && navigator.clipboard.writeText) {
            await navigator.clipboard.writeText(clean);
        }
        if (copyBtn) {
            copyBtn.textContent = '✓ Copied';
            clearTimeout(copyBtn._resetTimer);
            copyBtn._resetTimer = setTimeout(() => {
                copyBtn.textContent = '📋 Copy PNR';
            }, 1800);
        }
        showToast(`📋 Copied ${clean} to clipboard!`, 'success');
    } catch (err) {
        showToast(`PNR: ${clean}`, 'info');
    }
}

// -------------------------------------------------------------
// PNR STATUS TAB & CANCELLATION
// -------------------------------------------------------------
function initPnrForm() {
    const form = document.getElementById('pnr-form');
    if (!form) return;

    form.addEventListener('submit', (e) => {
        e.preventDefault();
        const pnr = document.getElementById('pnr-search-input').value.trim();
        lookupPnr(pnr);
    });
}

async function lookupPnr(pnr) {
    const resultBox = document.getElementById('pnr-result-box');
    resultBox.innerHTML = '<div style="padding:20px; text-align:center;">Looking up PNR from IRCTC Database...</div>';

    try {
        const res = await fetch(`/api/bookings/${encodeURIComponent(pnr)}`);
        const json = await res.json();

        if (json.success && json.data) {
            const b = json.data;
            const isConfirmed = b.status === 'CONFIRMED';
            const isWl = b.status === 'WAITING_LIST';

            resultBox.innerHTML = `
                <div class="glass-card">
                    <div style="display:flex; justify-content:space-between; align-items:center; border-bottom:1px solid rgba(255,255,255,0.1); padding-bottom:12px; margin-bottom:12px;">
                        <div>
                            <span class="card-kicker">PNR NUMBER</span>
                            <h3 style="color:#E9D9CA; font-family:'JetBrains Mono',monospace;">${escapeHtmlText(b.pnr)}</h3>
                        </div>
                        <div>
                            <span class="avail-status-pill ${isConfirmed ? 'available' : (isWl ? 'waiting' : '')}" style="font-size:13px;">
                                ${escapeHtmlText(b.statusLabel || b.status)}
                            </span>
                        </div>
                    </div>

                    <div style="display:grid; grid-template-columns:1fr 1fr; gap:12px; font-size:13px; margin-bottom:16px;">
                        <div><strong>Passenger:</strong> ${escapeHtmlText(b.passenger.name)} (${b.passenger.age} yrs, ${escapeHtmlText(b.passenger.category)})</div>
                        <div><strong>Train:</strong> ${escapeHtmlText(b.train.number)} - ${escapeHtmlText(b.train.name)}</div>
                        <div><strong>Route:</strong> ${escapeHtmlText(b.train.source)} ➔ ${escapeHtmlText(b.train.destination)}</div>
                        <div><strong>Class / Seats:</strong> ${escapeHtmlText(b.classDisplayName)} (${b.seatCount} seat(s))</div>
                        <div><strong>Quota / Concession:</strong> ${escapeHtmlText(b.quota || 'GENERAL')} (${escapeHtmlText(b.concessionSummary || 'Standard Fare')})</div>
                        <div><strong>Berth / Coach:</strong> ${escapeHtmlText(b.allocatedSeats || b.statusLabel || b.status)}</div>
                        <div><strong>Total Fare:</strong> ₹${b.fare.toFixed(2)}</div>
                        <div><strong>Booked At:</strong> ${escapeHtmlText(b.bookingTime)}</div>
                        ${b.status === 'CANCELLED' ? `<div><strong>Refund Credited:</strong> <span style="color:#34d399; font-weight:700;">₹${(b.refundAmount || 0).toFixed(2)}</span> (Fee: ₹${(b.cancellationFee || 0).toFixed(2)})</div>` : ''}
                    </div>

                    ${b.status !== 'CANCELLED' ? `
                        <div class="pnr-refund-box">
                            <div style="display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:8px; margin-bottom:6px;">
                                <label for="pnr-cancel-hours" style="font-size:12px; font-weight:700; color:#E9D9CA;">💸 Cancellation Window:</label>
                                <select id="pnr-cancel-hours" onchange="loadPnrRefundPreview('${b.pnr}')" style="width:auto; padding:5px 10px; font-size:12px;">
                                    <option value="72">&gt; 48 hrs before departure</option>
                                    <option value="24">12–48 hrs before departure (25%)</option>
                                    <option value="8">4–12 hrs before departure (50%)</option>
                                    <option value="2">&lt; 4 hrs / Chart Prepared (0%)</option>
                                </select>
                            </div>
                            <div id="pnr-refund-preview" style="font-size:12px; color:var(--text-muted);">Calculating refund estimate...</div>
                        </div>
                    ` : ''}

                    <div style="display:flex; flex-wrap:wrap; gap:10px; margin-top:12px;">
                        <button type="button" class="btn-book-class" onclick="displayErsTicket(allBookingsCache.find(x => x.pnr === '${b.pnr}') || ${JSON.stringify(b).replace(/"/g, '&quot;')})">View E-Ticket Slip</button>
                        <button type="button" class="btn-card-schedule" onclick="copyPnrToClipboard('${b.pnr}')">📋 Copy PNR</button>
                        ${b.status !== 'CANCELLED' ? `<button type="button" class="btn-card-rush" onclick="cancelBookingAction('${b.pnr}')">Cancel This Ticket</button>` : '<span style="color:#f87171; font-weight:700; align-self:center;">This ticket is CANCELLED</span>'}
                    </div>
                </div>
            `;
            if (b.status !== 'CANCELLED') {
                loadPnrRefundPreview(b.pnr);
            }
        } else {
            resultBox.innerHTML = `<div class="glass-alert amber">${escapeHtmlText(json.message || 'No record found for this PNR.')}</div>`;
        }
    } catch (err) {
        resultBox.innerHTML = `<div style="background:#ffebee; color:#c62828; padding:16px; border-radius:4px;">Error querying PNR: ${escapeHtmlText(err.message)}</div>`;
    }
}

async function loadPnrRefundPreview(pnr) {
    const previewBox = document.getElementById('pnr-refund-preview');
    const hoursSelect = document.getElementById('pnr-cancel-hours');
    if (!previewBox) return;
    const hours = hoursSelect ? hoursSelect.value : '72';
    try {
        const res = await fetch(`/api/bookings/${encodeURIComponent(pnr)}/refund-preview?hours=${encodeURIComponent(hours)}`);
        const json = await res.json();
        if (json.success && json.data) {
            const r = json.data;
            const pctText = typeof r.refundPercent === 'number' ? ` (${r.refundPercent.toFixed(0)}%)` : '';
            previewBox.innerHTML = `Estimated Refund: <strong style="color:${r.refundable ? '#0f8a3c' : '#c62828'};">₹${r.refundAmount.toFixed(2)}${pctText}</strong> &bull; Deduction: <strong>₹${r.cancellationFee.toFixed(2)}</strong> <span style="color:#666;">(${escapeHtmlText(r.ruleApplied || '')})</span>`;
        }
    } catch (err) {
        previewBox.textContent = 'Refund preview unavailable.';
    }
}

async function cancelBookingAction(pnr) {
    if (!confirm(`Are you sure you want to cancel ticket PNR: ${pnr}? If confirmed seats are released, Waiting List passengers will be automatically promoted.`)) {
        return;
    }

    const hoursSelect = document.getElementById('pnr-cancel-hours');
    const hours = hoursSelect ? hoursSelect.value : '72';

    try {
        const res = await fetch(`/api/bookings/${encodeURIComponent(pnr)}/cancel?hours=${encodeURIComponent(hours)}`, { method: 'POST' });
        const json = await res.json();
        if (json.success) {
            showToast('✅ Ticket cancelled successfully! Waiting List auto-promotion evaluated.', 'success');
            lookupPnr(pnr);
            refreshActiveTrainAvailability();
            pollAiFeedOnce();
        } else {
            showToast('Cancellation failed: ' + json.message, 'error');
        }
    } catch (err) {
        showToast('Error cancelling ticket: ' + err.message, 'error');
    }
}

// -------------------------------------------------------------
// WAITING LIST (WL) TAB
// -------------------------------------------------------------
async function loadWaitingListTab() {
    const container = document.getElementById('wl-content-area');
    if (!container) return;

    container.innerHTML = '<div style="padding:20px; text-align:center;">Loading active Waiting List queues...</div>';

    try {
        const res = await fetch('/api/trains');
        const json = await res.json();
        if (json.success && json.data) {
            const trains = json.data;
            let html = '<div style="display:flex; flex-direction:column; gap:16px;">';

            for (const t of trains) {
                const wlRes = await fetch(`/api/trains/${t.number}/waiting-list`);
                const wlJson = await wlRes.json();
                const wlList = wlJson.data || [];

                html += `
                    <div class="glass-card">
                        <div class="glass-card-head">
                            <h3>${t.number} - ${t.name} (${t.source} ➔ ${t.destination})</h3>
                            <span class="glass-badge">Waiting List: ${wlList.length}</span>
                        </div>
                        ${wlList.length === 0 ? '<p style="color:var(--text-muted); font-size:13px;">No passengers currently in Waiting List queue for this train.</p>' : `
                                <table class="ers-table">
                                    <thead>
                                        <tr>
                                            <th>Queue Rank</th>
                                            <th>PNR</th>
                                            <th>Passenger Name</th>
                                            <th>Age</th>
                                            <th>Class</th>
                                            <th>Seats</th>
                                            <th>Waitlisted At</th>
                                        </tr>
                                    </thead>
                                    <tbody>
                                        ${wlList.map(b => `
                                            <tr>
                                                <td><span style="color:#e65100; font-weight:800;">WL-${b.waitingListNumber}</span></td>
                                                <td><code>${b.pnr}</code></td>
                                                <td><strong>${b.passenger.name}</strong></td>
                                                <td>${b.passenger.age}</td>
                                                <td>${b.classDisplayName}</td>
                                                <td>${b.seatCount}</td>
                                                <td>${b.bookingTime}</td>
                                            </tr>
                                        `).join('')}
                                    </tbody>
                                </table>
                            `}
                    </div>
                `;
            }

            html += '</div>';
            container.innerHTML = html;
        }
    } catch (err) {
        container.innerHTML = `<div style="color:#d32f2f;">Failed to load Waiting List: ${err.message}</div>`;
    }
}

// -------------------------------------------------------------
// AVAILABILITY GRID TAB
// -------------------------------------------------------------
async function loadAvailabilityGrid() {
    const container = document.getElementById('availability-grid-container');
    if (!container) return;

    container.innerHTML = '<div style="padding:20px; text-align:center;">Fetching live availability across Indian Railways grid...</div>';

    try {
        const res = await fetch('/api/trains');
        const json = await res.json();
        if (json.success && json.data) {
            allDemoTrains = json.data;
            let html = `
                <table class="ers-table">
                    <thead>
                        <tr>
                            <th>Train No & Name</th>
                            <th>Origin ➔ Destination</th>
                            <th>Timings</th>
                            <th>Total Berths</th>
                            <th>Available Berths</th>
                            <th>Status</th>
                            <th>Action</th>
                        </tr>
                    </thead>
                    <tbody>
            `;

            allDemoTrains.forEach(t => {
                const isAvail = t.availableSeats > 0;
                const occ = typeof t.occupancyPercent === 'number'
                    ? t.occupancyPercent
                    : Math.round((1 - (t.availableSeats / (t.totalSeats || 1))) * 100);
                html += `
                    <tr>
                        <td><strong>${t.number}</strong><br><span style="color:#666; font-size:12px;">${t.name}</span></td>
                        <td>${t.source} ➔ ${t.destination}</td>
                        <td>${t.departureTime} - ${t.arrivalTime}</td>
                        <td>${t.totalSeats}</td>
                        <td><strong style="color:${isAvail ? '#0f8a3c' : '#d32f2f'};">${t.availableSeats}</strong> <span class="occupancy-pill ${occ >= 80 ? 'high' : ''}">${occ}%</span></td>
                        <td>
                            <span class="avail-status-pill ${isAvail ? 'available' : 'waiting'}">
                                ${isAvail ? `AVAILABLE (${t.availableSeats})` : 'FULL (WL ACTIVE)'}
                            </span>
                        </td>
                        <td>
                            <button class="btn-book-class" style="padding:4px 10px; font-size:11px;" onclick="switchTab('search-tab'); openBookingModal('${t.number}', 'GENERAL');">Book</button>
                            <button class="btn-card-rush" style="padding:4px 8px; font-size:11px;" onclick="triggerTatkalRushOnTrain('${t.number}')">⚡ Rush</button>
                        </td>
                    </tr>
                `;
            });

            html += '</tbody></table>';
            container.innerHTML = html;
        }
    } catch (err) {
        container.innerHTML = `<div style="color:#d32f2f;">Failed to load availability: ${err.message}</div>`;
    }
}

// -------------------------------------------------------------
// BOOKING HISTORY TAB
// -------------------------------------------------------------
async function loadBookingHistory(statusFilter = 'ALL', btn = null) {
    const container = document.getElementById('history-content-area');
    const summaryBar = document.getElementById('history-summary-bar');
    if (!container) return;

    activeHistoryFilter = statusFilter || 'ALL';
    if (btn) {
        document.querySelectorAll('#history-tab .train-type-filter-bar .chip-btn').forEach(b => b.classList.remove('active'));
        btn.classList.add('active');
    }

    container.innerHTML = '<div style="padding:20px; text-align:center;">Retrieving booking audit history...</div>';

    try {
        const allRes = await fetch('/api/bookings');
        const allJson = await allRes.json();
        if (allJson.success && allJson.data) {
            allBookingsCache = allJson.data;
            const confirmedCount = allBookingsCache.filter(b => b.status === 'CONFIRMED').length;
            const wlCount = allBookingsCache.filter(b => b.status === 'WAITING_LIST').length;
            const cancelledCount = allBookingsCache.filter(b => b.status === 'CANCELLED').length;
            if (summaryBar) {
                summaryBar.innerHTML = `
                    <span class="history-stat-pill">Total: <strong>${allBookingsCache.length}</strong></span>
                    <span class="history-stat-pill confirmed">Confirmed: <strong>${confirmedCount}</strong></span>
                    <span class="history-stat-pill waiting">WL: <strong>${wlCount}</strong></span>
                    <span class="history-stat-pill cancelled">Cancelled: <strong>${cancelledCount}</strong></span>
                `;
            }

            let rows = allBookingsCache;
            if (activeHistoryFilter !== 'ALL') {
                const filteredRes = await fetch(`/api/bookings?status=${encodeURIComponent(activeHistoryFilter)}`);
                const filteredJson = await filteredRes.json();
                if (filteredJson.success && filteredJson.data) {
                    rows = filteredJson.data;
                }
            }
            allBookingsFilteredCache = rows;
            filterBookingHistoryByQuery();
        }
    } catch (err) {
        container.innerHTML = `<div style="color:#d32f2f;">Failed to load history: ${err.message}</div>`;
    }
}

let allBookingsFilteredCache = [];

function filterBookingHistoryByQuery() {
    const queryEl = document.getElementById('history-search-input');
    const clearBtn = document.getElementById('history-search-clear-btn');
    const q = queryEl ? queryEl.value.trim().toLowerCase() : '';
    if (clearBtn) {
        clearBtn.classList.toggle('hidden', q.length === 0);
    }
    const source = allBookingsFilteredCache.length || activeHistoryFilter !== 'ALL'
        ? allBookingsFilteredCache
        : allBookingsCache;
    if (!q) {
        renderBookingHistoryRows(source);
        return;
    }
    const matched = source.filter(b => {
        const pnr = (b.pnr || '').toLowerCase();
        const name = (b.passenger?.name || '').toLowerCase();
        const trainNum = (b.train?.number || '').toLowerCase();
        const trainName = (b.train?.name || '').toLowerCase();
        const quota = (b.quota || '').toLowerCase();
        return pnr.includes(q) || name.includes(q) || trainNum.includes(q) || trainName.includes(q) || quota.includes(q);
    });
    renderBookingHistoryRows(matched, q);
}

function clearHistorySearch() {
    const queryEl = document.getElementById('history-search-input');
    if (queryEl) {
        queryEl.value = '';
        filterBookingHistoryByQuery();
        queryEl.focus();
    }
}

function renderBookingHistoryRows(rows, queryText = '') {
    const container = document.getElementById('history-content-area');
    if (!container) return;

    if (!rows || rows.length === 0) {
        const filterLabel = activeHistoryFilter === 'ALL' ? '' : activeHistoryFilter.replace('_', ' ').toLowerCase() + ' ';
        const querySuffix = queryText ? ` matching "${escapeHtmlText(queryText)}"` : '';
        container.innerHTML = `<div class="glass-empty-box">No ${escapeHtmlText(filterLabel)}reservations found${querySuffix}.</div>`;
        return;
    }

    let html = `
        <table class="ers-table">
            <thead>
                <tr>
                    <th>PNR</th>
                    <th>Status</th>
                    <th>Passenger</th>
                    <th>Train</th>
                    <th>Route</th>
                    <th>Class / Seats</th>
                    <th>Fare</th>
                    <th>Actions</th>
                </tr>
            </thead>
            <tbody>
    `;

    rows.forEach(b => {
        const isConfirmed = b.status === 'CONFIRMED';
        const isWl = b.status === 'WAITING_LIST';
        const statusClass = isConfirmed ? 'available' : (isWl ? 'waiting' : '');
        const badges = `${b.passenger.isSenior ? ' 👵' : ''}${b.passenger.isDivyang ? ' ♿' : ''}`;
        const refundNote = b.status === 'CANCELLED' && b.refundAmount > 0
            ? `<br><span class="history-meta-tag" style="color:#0f8a3c;">Refund: ₹${b.refundAmount.toFixed(2)}</span>`
            : '';
        const safePnr = escapeHtmlText(b.pnr);

        html += `
            <tr>
                <td><code>${safePnr}</code></td>
                <td><span class="avail-status-pill ${statusClass}">${escapeHtmlText(b.statusLabel || b.status)}</span></td>
                <td>${escapeHtmlText(b.passenger.name)} (${b.passenger.age}y${badges})</td>
                <td>${escapeHtmlText(b.train.number)} - ${escapeHtmlText(b.train.name)}</td>
                <td>${escapeHtmlText(b.train.source)} ➔ ${escapeHtmlText(b.train.destination)}</td>
                <td>${escapeHtmlText(b.classDisplayName)} (${b.seatCount})<br><span class="history-meta-tag">${escapeHtmlText(b.quota || 'GENERAL')} • ${escapeHtmlText(b.allocatedSeats || b.statusLabel || b.status)}</span></td>
                <td>₹${b.fare.toFixed(2)}${refundNote}</td>
                <td>
                    <button type="button" class="btn-card-schedule" style="padding:5px 10px; font-size:11px;" onclick="openHistoryErs('${safePnr}')">View E-Ticket</button>
                    ${b.status !== 'CANCELLED' ? `<button type="button" class="btn-card-rush" style="padding:5px 10px; font-size:11px;" onclick="cancelBookingAction('${safePnr}')">Cancel</button>` : ''}
                </td>
            </tr>
        `;
    });

    html += '</tbody></table>';
    container.innerHTML = html;
}

function openHistoryErs(pnr) {
    const match = allBookingsCache.find(b => b.pnr === pnr)
        || allBookingsFilteredCache.find(b => b.pnr === pnr);
    if (match) {
        displayErsTicket(match);
    } else {
        showToast(`Could not locate ticket ${pnr}`, 'error');
    }
}

// -------------------------------------------------------------
// TOAST NOTIFICATIONS
// -------------------------------------------------------------
function showToast(message, type = 'info') {
    let toast = document.getElementById('irctc-toast');
    if (!toast) {
        toast = document.createElement('div');
        toast.id = 'irctc-toast';
        toast.style.cssText = 'position:fixed; bottom:24px; left:50%; transform:translateX(-50%); z-index:1100; padding:11px 20px; border-radius:999px; color:#fff; font-size:13px; font-weight:600; backdrop-filter:blur(16px); border:1px solid rgba(255,255,255,0.2); box-shadow:0 12px 32px rgba(0,0,0,0.45); display:none;';
        document.body.appendChild(toast);
    }

    toast.textContent = message;
    if (type === 'error') {
        toast.style.background = 'rgba(185, 28, 28, 0.9)';
    } else if (type === 'success') {
        toast.style.background = 'rgba(5, 150, 105, 0.9)';
    } else {
        toast.style.background = 'rgba(77, 96, 128, 0.94)';
    }

    toast.style.display = 'block';
    setTimeout(() => {
        toast.style.display = 'none';
    }, 4000);
}

// =========================================================================
// 1. NATIVE WEB AUDIO API SYNTHESIZER
// =========================================================================
let audioCtx = null;
let isAudioMuted = false;

function initWebAudio() {
    isAudioMuted = localStorage.getItem('irctc_audio_muted') === 'true';
    updateAudioBtn();
}

function getAudioContext() {
    if (!audioCtx) {
        const AudioContextClass = window.AudioContext || window.webkitAudioContext;
        if (AudioContextClass) {
            audioCtx = new AudioContextClass();
        }
    }
    if (audioCtx && audioCtx.state === 'suspended') {
        audioCtx.resume();
    }
    return audioCtx;
}

function toggleAudio() {
    isAudioMuted = !isAudioMuted;
    localStorage.setItem('irctc_audio_muted', isAudioMuted);
    updateAudioBtn();
    if (!isAudioMuted) {
        playAudioTone('click');
        showToast('🔊 Web Audio Sound Effects Enabled', 'info');
    } else {
        showToast('🔇 Web Audio Muted', 'info');
    }
}

function updateAudioBtn() {
    const btn = document.getElementById('audio-toggle-btn');
    if (btn) {
        btn.textContent = isAudioMuted ? '🔇' : '🔊';
        btn.classList.toggle('muted', isAudioMuted);
        btn.title = isAudioMuted ? 'Audio Muted (Click to enable)' : 'Audio ON (Click to mute)';
    }
}

function playAudioTone(type) {
    if (isAudioMuted) return;
    try {
        const ctx = getAudioContext();
        if (!ctx) return;

        const now = ctx.currentTime;
        if (type === 'whistle') {
            // Authentic dual-tone train horn chords (311Hz D#4 & 370Hz F#4)
            [311.13, 369.99].forEach(freq => {
                const osc = ctx.createOscillator();
                const gain = ctx.createGain();
                osc.type = 'triangle';
                osc.frequency.setValueAtTime(freq, now);
                gain.gain.setValueAtTime(0, now);
                gain.gain.linearRampToValueAtTime(0.12, now + 0.1);
                gain.gain.exponentialRampToValueAtTime(0.001, now + 1.2);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(now);
                osc.stop(now + 1.2);
            });
        } else if (type === 'tatkalRush') {
            // Charging sci-fi sweep
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sawtooth';
            osc.frequency.setValueAtTime(140, now);
            osc.frequency.exponentialRampToValueAtTime(880, now + 0.6);
            gain.gain.setValueAtTime(0.1, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.8);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.8);
        } else if (type === 'bookingSuccess') {
            // Triumphant 3-note arpeggio C5 (523Hz), E5 (659Hz), G5 (784Hz)
            [523.25, 659.25, 783.99].forEach((freq, i) => {
                const osc = ctx.createOscillator();
                const gain = ctx.createGain();
                osc.type = 'sine';
                osc.frequency.setValueAtTime(freq, now + i * 0.12);
                gain.gain.setValueAtTime(0, now + i * 0.12);
                gain.gain.linearRampToValueAtTime(0.15, now + i * 0.12 + 0.02);
                gain.gain.exponentialRampToValueAtTime(0.001, now + i * 0.12 + 0.5);
                osc.connect(gain);
                gain.connect(ctx.destination);
                osc.start(now + i * 0.12);
                osc.stop(now + i * 0.12 + 0.5);
            });
        } else if (type === 'error') {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'square';
            osc.frequency.setValueAtTime(160, now);
            gain.gain.setValueAtTime(0.1, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.35);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.35);
        } else if (type === 'click') {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(900, now);
            gain.gain.setValueAtTime(0.06, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.04);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.04);
        } else if (type === 'flip') {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(320, now);
            osc.frequency.linearRampToValueAtTime(480, now + 0.15);
            gain.gain.setValueAtTime(0.08, now);
            gain.gain.exponentialRampToValueAtTime(0.001, now + 0.2);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now);
            osc.stop(now + 0.2);
        }
    } catch (e) {
        console.warn('Web Audio warning:', e);
    }
}

// =========================================================================
// 2. GLASS HEADER & SUBTLE SCROLL EFFECTS
// =========================================================================
function initScrollEffects() {
    const header = document.querySelector('.glass-header');
    const arc = document.querySelector('.glass-horizon-arc');

    const updateHeaderOnScroll = () => {
        const y = window.scrollY || window.pageYOffset || 0;
        if (header) {
            header.classList.toggle('scrolled', y > 24);
        }
        if (arc) {
            arc.style.transform = `translateX(-50%) translateY(${Math.min(y * 0.14, 90)}px)`;
        }
    };

    window.addEventListener('scroll', updateHeaderOnScroll, { passive: true });
    updateHeaderOnScroll();

    const revealTargets = document.querySelectorAll('.reveal-on-scroll');
    if ('IntersectionObserver' in window && revealTargets.length) {
        const observer = new IntersectionObserver((entries) => {
            entries.forEach((entry) => {
                if (entry.isIntersecting) {
                    entry.target.classList.add('is-visible');
                    observer.unobserve(entry.target);
                }
            });
        }, { threshold: 0.08, rootMargin: '0px 0px -24px 0px' });

        revealTargets.forEach((el) => observer.observe(el));
    } else {
        revealTargets.forEach((el) => el.classList.add('is-visible'));
    }
}
