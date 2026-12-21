/**
 * Ask DISHA 2.0 - Local Conversational AI Assistant
 * Powered by pure local NLP with no external cloud API dependencies.
 */

let dishaInitialized = false;
let dishaRequestInFlight = false;
const dishaPromptHistory = [];
let dishaPromptCursor = -1;

document.addEventListener('DOMContentLoaded', () => {
    initDishaChat();
});

function initDishaChat() {
    const trigger = document.getElementById('disha-trigger');
    const dialog = document.getElementById('disha-dialog');
    const closeBtn = document.getElementById('disha-close');
    const helpBtn = document.getElementById('disha-help-btn');
    const clearBtn = document.getElementById('disha-clear');
    const sendBtn = document.getElementById('disha-send');
    const input = document.getElementById('disha-input');

    if (!trigger || !dialog) return;

    trigger.addEventListener('click', () => {
        const isHidden = dialog.classList.toggle('hidden');
        trigger.setAttribute('aria-expanded', String(!isHidden));
        if (!isHidden && !dishaInitialized) {
            dishaInitialized = true;
            sendToDisha(""); // Fetch welcome greeting
            setTimeout(() => input.focus(), 200);
        }
    });

    trigger.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
            e.preventDefault();
            trigger.click();
        }
    });

    if (closeBtn) {
        closeBtn.addEventListener('click', () => {
            dialog.classList.add('hidden');
            trigger.setAttribute('aria-expanded', 'false');
            trigger.focus();
        });
    }

    dialog.addEventListener('keydown', (e) => {
        if (e.key === 'Escape' && !dialog.classList.contains('hidden')) {
            dialog.classList.add('hidden');
            trigger.setAttribute('aria-expanded', 'false');
            trigger.focus();
        }
    });

    if (helpBtn) {
        helpBtn.addEventListener('click', () => {
            if (dishaRequestInFlight) return;
            dishaInitialized = true;
            appendDishaMessage('What can you do?', 'user');
            sendToDisha('what can you do');
        });
    }

    if (clearBtn) {
        clearBtn.addEventListener('click', () => {
            resetDishaConversation();
            if (input) input.focus();
        });
    }

    if (sendBtn && input) {
        sendBtn.addEventListener('click', () => submitDishaUserMessage());
        input.addEventListener('keydown', (e) => {
            if (e.key === 'Enter') {
                e.preventDefault();
                submitDishaUserMessage();
            } else if (e.key === 'ArrowUp' && dishaPromptHistory.length > 0) {
                e.preventDefault();
                dishaPromptCursor = dishaPromptCursor <= 0 ? dishaPromptHistory.length - 1 : dishaPromptCursor - 1;
                input.value = dishaPromptHistory[dishaPromptCursor];
            } else if (e.key === 'ArrowDown' && dishaPromptHistory.length > 0) {
                e.preventDefault();
                if (dishaPromptCursor >= dishaPromptHistory.length - 1 || dishaPromptCursor === -1) {
                    dishaPromptCursor = -1;
                    input.value = '';
                } else {
                    dishaPromptCursor += 1;
                    input.value = dishaPromptHistory[dishaPromptCursor];
                }
            }
        });
    }
}

function openDisha() {
    const dialog = document.getElementById('disha-dialog');
    const trigger = document.getElementById('disha-trigger');
    if (dialog) {
        dialog.classList.remove('hidden');
        if (trigger) trigger.setAttribute('aria-expanded', 'true');
        if (!dishaInitialized) {
            dishaInitialized = true;
            sendToDisha("");
        }
        const input = document.getElementById('disha-input');
        if (input) setTimeout(() => input.focus(), 200);
    }
}

function resetDishaConversation() {
    const messagesArea = document.getElementById('disha-messages');
    const suggRow = document.getElementById('disha-suggestions');
    if (messagesArea) messagesArea.innerHTML = '';
    if (suggRow) suggRow.innerHTML = '';
    dishaPromptCursor = -1;
    dishaInitialized = true;
    sendToDisha("");
}

function submitDishaUserMessage() {
    const input = document.getElementById('disha-input');
    if (!input || dishaRequestInFlight) return;
    const msg = input.value.trim();
    if (!msg) return;

    if (dishaPromptHistory[dishaPromptHistory.length - 1] !== msg) {
        dishaPromptHistory.push(msg);
    }
    dishaPromptCursor = -1;

    if (window.playAudioTone) window.playAudioTone('click');
    appendDishaMessage(msg, 'user');
    input.value = '';
    sendToDisha(msg);
}

async function sendToDisha(message) {
    const messagesArea = document.getElementById('disha-messages');
    const sendBtn = document.getElementById('disha-send');
    const statusSub = document.getElementById('disha-status-subtitle');
    if (!messagesArea) return;
    dishaRequestInFlight = true;
    messagesArea.setAttribute('aria-busy', 'true');
    if (sendBtn) sendBtn.disabled = true;
    if (statusSub) statusSub.textContent = 'Processing local NLP query...';
    
    // Add typing indicator
    const typingElem = document.createElement('div');
    typingElem.className = 'disha-msg bot typing-indicator';
    typingElem.setAttribute('role', 'status');
    typingElem.innerHTML = '<em>Ask DISHA is thinking...</em>';
    messagesArea.appendChild(typingElem);
    messagesArea.scrollTop = messagesArea.scrollHeight;

    try {
        const res = await fetch('/api/ai/disha', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ message: message })
        });
        const json = await res.json();
        
        // Remove typing
        typingElem.remove();

        if (json.success && json.data) {
            const data = json.data;
            if (window.playAudioTone) window.playAudioTone('flip');
            appendDishaMessage(data.reply, 'bot');
            renderDishaSuggestions(data.suggestions);

            // Handle Action
            if (data.actionType && data.actionPayload) {
                handleDishaAction(data.actionType, data.actionPayload);
            }
        } else {
            appendDishaMessage("I apologize, my NLP engine encountered a brief hiccup. Please ask again.", 'bot');
        }
    } catch (err) {
        typingElem.remove();
        appendDishaMessage("Unable to connect to local DISHA service. Please ensure WebServer is running.", 'bot');
    } finally {
        dishaRequestInFlight = false;
        messagesArea.setAttribute('aria-busy', 'false');
        if (sendBtn) sendBtn.disabled = false;
        if (statusSub) statusSub.textContent = 'Multi-Modal Local NLP Concierge';
    }
}

function appendDishaMessage(text, sender) {
    const messagesArea = document.getElementById('disha-messages');
    if (!messagesArea) return;

    const msgElem = document.createElement('div');
    msgElem.className = `disha-msg ${sender}`;

    // Escape raw HTML first, then convert simple markdown (**bold**, - bullets, `code`) to HTML
    const escaped = String(text || '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;');
    let formatted = escaped
        .replace(/### (.*?)\n/g, '<h4 style="margin:4px 0; color:#E9D9CA;">$1</h4>')
        .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
        .replace(/`(.*?)`/g, '<code style="background:rgba(244,114,30,0.2); padding:1px 5px; border-radius:4px; color:#E9D9CA;">$1</code>')
        .replace(/\n\n/g, '<br><br>')
        .replace(/- (.*?)\n/g, '• $1<br>');

    const timeLabel = new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    const footer = document.createElement('div');
    footer.className = 'disha-msg-footer';

    const timeSpan = document.createElement('span');
    timeSpan.className = 'disha-msg-time';
    timeSpan.setAttribute('aria-hidden', 'true');
    timeSpan.textContent = timeLabel;

    msgElem.innerHTML = formatted;
    if (sender === 'bot') {
        const copyBtn = document.createElement('button');
        copyBtn.type = 'button';
        copyBtn.className = 'disha-copy-btn';
        copyBtn.textContent = 'Copy';
        copyBtn.setAttribute('aria-label', 'Copy DISHA reply to clipboard');
        copyBtn.addEventListener('click', async () => {
            try {
                await navigator.clipboard.writeText(String(text || ''));
                copyBtn.textContent = 'Copied';
                setTimeout(() => { copyBtn.textContent = 'Copy'; }, 1500);
            } catch (_) {
                copyBtn.textContent = 'Failed';
                setTimeout(() => { copyBtn.textContent = 'Copy'; }, 1500);
            }
        });
        footer.appendChild(copyBtn);
    }
    footer.appendChild(timeSpan);
    msgElem.appendChild(footer);
    messagesArea.appendChild(msgElem);
    messagesArea.scrollTop = messagesArea.scrollHeight;
}

function renderDishaSuggestions(suggestions) {
    const suggRow = document.getElementById('disha-suggestions');
    if (!suggRow) return;

    suggRow.innerHTML = '';
    if (!suggestions || suggestions.length === 0) return;

    suggestions.forEach(s => {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'disha-pill-btn';
        btn.textContent = s;
        btn.title = s;
        btn.setAttribute('aria-label', `Ask DISHA: ${s}`);
        btn.onclick = () => {
            if (dishaRequestInFlight) return;
            if (dishaPromptHistory[dishaPromptHistory.length - 1] !== s) {
                dishaPromptHistory.push(s);
            }
            dishaPromptCursor = -1;
            appendDishaMessage(s, 'user');
            sendToDisha(s);
        };
        suggRow.appendChild(btn);
    });
}

function handleDishaAction(actionType, payload) {
    console.log("[DISHA Action]", actionType, payload);
    if (actionType === 'APPLY_SEARCH') {
        if (payload.source && payload.destination) {
            setStation('source', payload.source);
            setStation('dest', payload.destination);
            switchTab('search-tab');
            searchTrains(payload.source, payload.destination, 'ALL');
        }
    } else if (actionType === 'SHOW_PNR' && payload.pnr) {
        switchTab('pnr-tab');
        const pnrInput = document.getElementById('pnr-search-input');
        if (pnrInput) {
            pnrInput.value = payload.pnr;
            lookupPnr(payload.pnr);
        }
    } else if (actionType === 'SELECT_TRAIN' && payload.trainNumber) {
        switchTab('search-tab');
        openBookingModal(payload.trainNumber, 'GENERAL');
    } else if (actionType === 'SHOW_SCHEDULE' && payload.trainNumber) {
        switchTab('search-tab');
        openScheduleModal(payload.trainNumber);
    } else if (actionType === 'OPEN_VACATION' && typeof openVacationForDestination === 'function') {
        openVacationForDestination(payload.source || 'Bengaluru', payload.destination || 'Mysuru');
    } else if (actionType === 'SWITCH_TAB' && payload.tab) {
        switchTab(payload.tab);
    } else if (actionType === 'REFRESH_FEED') {
        pollAiFeedOnce();
    }
}
