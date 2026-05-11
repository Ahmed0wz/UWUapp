// DATA PERSISTENCE

function saveEvents() { saveToStorage(STORAGE_KEYS.EVENTS(state.currentUser), events); syncDebounce(); updateWidgetData(); }
function loadEvents() {
    const saved = loadFromStorage(STORAGE_KEYS.EVENTS(state.currentUser)) || [];
    const hadInstances = saved.some(e => e.parentId);
    events = saved.filter(e => !e.parentId);
    if (!saved.length || hadInstances) saveEvents();
}

function saveTheme() { saveToStorage(STORAGE_KEYS.THEME(state.currentUser), { isDarkMode: state.isDarkMode, currentTheme: state.currentTheme }); }
function loadTheme() {
    const saved = loadFromStorage(STORAGE_KEYS.THEME(state.currentUser));
    if (saved) {
        state.isDarkMode = saved.isDarkMode || false;
        state.currentTheme = saved.currentTheme || 'default';
        applyTheme(state.currentTheme, state.isDarkMode ? 'dark' : 'light');
    } else { checkSystemTheme(); }
}

function applyTheme(themeId, mode) {
    let theme = THEMES.find(t => t.id === themeId);
    // Check custom themes if not found in presets
    if (!theme) {
        const custom = loadCustomThemes().find(t => t.id === themeId);
        if (custom) theme = custom;
    }
    if (!theme) theme = THEMES[0];
    // Gradient themes are dark-only — use dark vars regardless of mode toggle
    const effectiveMode = theme.gradient ? 'dark' : mode;
    const vars = effectiveMode === 'dark' ? theme.dark : theme.light;
    const root = document.documentElement;

    // Reset all vars from previous theme (including gradient vars)
    const gradientVars = ['--sidebar-gradient','--header-gradient','--accent-gradient','--accent-2'];
    const defaults = THEMES[0];
    const defaultVars = effectiveMode === 'dark' ? defaults.dark : defaults.light;
    [...Object.keys(defaultVars), ...gradientVars].forEach(k => root.style.removeProperty(k));

    // Apply theme vars
    Object.entries(vars).forEach(([k, v]) => root.style.setProperty(k, v));

    // Apply dark class
    if (effectiveMode === 'dark') root.classList.add('dark');
    else root.classList.remove('dark');

    // Toggle gradient-theme class for any gradient-specific CSS
    root.classList.toggle('gradient-theme', !!theme.gradient);

    // Re-apply custom CSS vars so they override the theme's inline styles
    const savedCustomCSS = loadFromStorage(STORAGE_KEYS.CUSTOM_CSS) || '';
    if (savedCustomCSS) applyCustomCSS(savedCustomCSS);

    state.isDarkMode   = effectiveMode === 'dark';
    state.currentTheme = themeId;
    updateThemeToggleUI();
}

function updateThemeToggleUI() {
    const dot = $('themeToggleDot'), text = $('themeText'), icon = $('themeIcon');
    const dark = state.isDarkMode;
    if (dot)  dot.style.transform = dark ? 'translateX(16px)' : 'translateX(0)';
    if (text) text.textContent = dark ? 'Light Mode' : 'Dark Mode';
    if (icon) icon.innerHTML = dark
        ? '<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 3v1m0 16v1m9-9h-1M4 12H3m15.364 6.364l-.707-.707M6.343 6.343l-.707-.707m12.728 0l-.707.707M6.343 17.657l-.707.707M16 12a4 4 0 11-8 0 4 4 0 018 0z"/>'
        : '<path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M20.354 15.354A9 9 0 018.646 3.646 9.003 9.003 0 0012 21a9.003 9.003 0 008.354-5.646z"/>';
}

function setTheme(mode) { applyTheme(state.currentTheme || 'default', mode); saveTheme(); }

function saveBackground() {
    if (state.backgroundImage) {
        const sizeEstimate = Math.ceil(state.backgroundImage.length * 3 / 4 / 1024);
        if (sizeEstimate > 3000) console.warn(`Background image is large (~${sizeEstimate}KB). This may cause localStorage issues.`);
    }
    return saveToStorage(STORAGE_KEYS.BACKGROUND(state.currentUser), {
        image: state.backgroundImage,
        opacity: state.backgroundOpacity,
        scope: state.backgroundScope
    });
}

function saveAsMonthlyBackground() {
    if (!state.backgroundImage) return;
    const monthKey = dateToLocalString(state.currentDate).substring(0, 7);
    state.monthlyBackgrounds[monthKey] = {
        image: state.backgroundImage,
        opacity: state.backgroundOpacity
    };
    saveMonthlyBg();
    applyBackground();
}

function removeMonthlyBackground() {
    const monthKey = dateToLocalString(state.currentDate).substring(0, 7);
    delete state.monthlyBackgrounds[monthKey];
    saveMonthlyBg();
    applyBackground();
    updateMonthlyBgUI();
}

function updateMonthlyBgUI() {
    const monthKey = dateToLocalString(state.currentDate).substring(0, 7);
    const hasMontly = !!state.monthlyBackgrounds[monthKey];
    const monthlyBtn = document.getElementById('saveMonthlyBgBtn');
    const removeMonthlyBtn = document.getElementById('removeMonthlyBgBtn');
    if (monthlyBtn) monthlyBtn.classList.toggle('hidden', hasMontly);
    if (removeMonthlyBtn) removeMonthlyBtn.classList.toggle('hidden', !hasMontly);
    // Show current month label
    const label = document.getElementById('monthlyBgLabel');
    if (label) {
        const [y, m] = monthKey.split('-');
        label.textContent = t('monthNamesShort')[parseInt(m)-1] + ' ' + y;
    }
}
function loadBackground() {
    const saved = loadFromStorage(STORAGE_KEYS.BACKGROUND(state.currentUser));
    if (saved && saved.image) {
        state.backgroundImage = saved.image;
        state.backgroundOpacity = saved.opacity || 0.5;
        state.backgroundScope = saved.scope || 'month';
        const bgControls = document.getElementById('bgControls');
        const bgPreview = document.getElementById('bgPreview');
        const opacitySlider = document.querySelector('.opacity-slider');
        const opacityValue = document.getElementById('opacityValue');
        if (bgControls) bgControls.classList.remove('hidden');
        if (bgPreview) { bgPreview.classList.remove('hidden'); bgPreview.style.backgroundImage = `url(${state.backgroundImage})`; }
        if (opacitySlider) opacitySlider.value = state.backgroundOpacity * 100;
        if (opacityValue) opacityValue.textContent = `${Math.round(state.backgroundOpacity * 100)}%`;
        setBackgroundScope(state.backgroundScope);
        applyBackground();
    }
}

function saveCalendars() { saveToStorage(STORAGE_KEYS.CALENDARS(state.currentUser), state.calendars); }
function loadCalendars() {
    const saved = loadFromStorage(STORAGE_KEYS.CALENDARS(state.currentUser));
    state.calendars = (saved?.length > 0) ? saved : [...DEFAULT_CALENDARS];
    if (!saved?.length) saveCalendars();
    state.activeCalendars = loadFromStorage(STORAGE_KEYS.CALENDARS(state.currentUser) + '_active')
        || state.calendars.map(c => c.id);
    renderCalendarList();
}

// THEME MANAGEMENT

// ── Custom Theme Storage ──────────────────────────────────────────────────

function loadCustomThemes() {
    return loadFromStorage(STORAGE_KEYS.CUSTOM_THEMES) || [];
}

function saveCustomThemes(themes) {
    saveToStorage(STORAGE_KEYS.CUSTOM_THEMES, themes);
}

function loadCustomCSS() {
    const css = loadFromStorage(STORAGE_KEYS.CUSTOM_CSS) || '';
    applyCustomCSS(css);
}

function applyCustomCSS(css) {
    // Inject the full CSS as a stylesheet (for classes, selectors, etc.)
    let tag = document.getElementById('uwu-custom-css');
    if (!tag) {
        tag = document.createElement('style');
        tag.id = 'uwu-custom-css';
        document.head.appendChild(tag);
    }
    tag.textContent = css || '';

    // Also extract any CSS variables declared in :root {} blocks and apply
    // them as inline styles — this gives them higher priority than applyTheme()
    // which also uses inline styles (element.style.setProperty).
    // Without this, theme inline styles would always win over the stylesheet.
    const root = document.documentElement;

    // Clear any previously-injected custom vars first
    const prev = root.getAttribute('data-custom-vars') || '';
    if (prev) prev.split(',').forEach(k => { if (k) root.style.removeProperty(k); });

    if (!css) { root.removeAttribute('data-custom-vars'); return; }

    const customVars = [];
    // Match all :root { ... } blocks (handles multiline)
    const rootBlocks = css.match(/:root\s*\{([^}]*)\}/gs) || [];
    rootBlocks.forEach(block => {
        const inner = block.replace(/:root\s*\{/, '').replace(/\}$/, '');
        const lines = inner.split(';');
        lines.forEach(line => {
            const m = line.match(/\s*(--[\w-]+)\s*:\s*(.+)/);
            if (m) {
                const key = m[1].trim();
                const val = m[2].trim();
                root.style.setProperty(key, val);
                customVars.push(key);
            }
        });
    });
    // Store which vars we set so we can clear them on next call
    root.setAttribute('data-custom-vars', customVars.join(','));

    // If custom CSS sets gradient variables, ensure .gradient-theme is active
    // so the gradient zone selectors in styles.css apply
    if (customVars.some(k => k.includes('gradient'))) {
        root.classList.add('gradient-theme');
    }
}

function saveCustomCSS(css) {
    saveToStorage(STORAGE_KEYS.CUSTOM_CSS, css);
    applyCustomCSS(css);
}

// ── Custom Theme Editor ───────────────────────────────────────────────────

const THEME_EDITOR_FIELDS = [
    { key: '--bg-primary',          label: 'Background',        labelAr: 'الخلفية' },
    { key: '--bg-secondary',        label: 'Cards / Panels',    labelAr: 'البطاقات' },
    { key: '--bg-tertiary',         label: 'Inputs / Hover',    labelAr: 'المدخلات' },
    { key: '--text-primary',        label: 'Text',              labelAr: 'النص' },
    { key: '--text-secondary',      label: 'Subtle Text',       labelAr: 'نص ثانوي' },
    { key: '--border-color',        label: 'Borders',           labelAr: 'الحدود' },
    { key: '--accent',              label: 'Accent Color',      labelAr: 'لون التمييز' },
];

function _getComputedVar(varName) {
    return getComputedStyle(document.documentElement).getPropertyValue(varName).trim() || '#888888';
}

function _hexToNormalized(hex) {
    // Ensure the value is a valid 6-digit hex for <input type="color">
    hex = hex.trim();
    if (hex.startsWith('#') && hex.length === 7) return hex;
    if (hex.startsWith('#') && hex.length === 4) {
        return '#' + hex[1]+hex[1] + hex[2]+hex[2] + hex[3]+hex[3];
    }
    // Handle rgb() from computed style
    const m = hex.match(/rgb\((\d+),\s*(\d+),\s*(\d+)\)/);
    if (m) return '#' + [m[1],m[2],m[3]].map(n => parseInt(n).toString(16).padStart(2,'0')).join('');
    return '#888888';
}

function openThemeEditor(existingId) {
    const ar = state.language === 'ar';
    const existingCustom = existingId ? loadCustomThemes().find(t => t.id === existingId) : null;
    const isEditing = !!existingCustom;
    const isGradient = !!existingCustom?.gradient;

    // Seed initial values
    const initialVars = {};
    THEME_EDITOR_FIELDS.forEach(f => {
        if (existingCustom) {
            const vars = existingCustom.dark;
            initialVars[f.key] = vars[f.key] || _hexToNormalized(_getComputedVar(f.key));
        } else {
            initialVars[f.key] = _hexToNormalized(_getComputedVar(f.key));
        }
    });

    // Gradient seed colors (4 colors + accent)
    const gradC1     = existingCustom?.gradC1     || '#0d002a';
    const gradC2     = existingCustom?.gradC2     || '#001a2a';
    const gradC3     = existingCustom?.gradC3     || '#001a1a';
    const gradC4     = existingCustom?.gradC4     || '#0a000d';
    const gradAccent = existingCustom?.gradAccent || '#00ff9f';

    const existing = document.getElementById('themeEditorModal');
    if (existing) existing.remove();

    const modal = document.createElement('div');
    modal.id = 'themeEditorModal';
    modal.className = 'fixed inset-0 modal-backdrop flex items-center justify-center z-[60]';

    const defaultName = isEditing ? existingCustom.name : (ar ? 'ثيم جديد' : 'My Theme');

    const pickerRows = THEME_EDITOR_FIELDS.map(f => `
        <div class="flex items-center gap-3 py-2.5 border-b theme-border last:border-0">
            <label class="flex-1 text-sm theme-text">${ar ? f.labelAr : f.label}</label>
            <input type="color" id="tep_${f.key.replace(/--/g,'').replace(/-/g,'_')}"
                value="${_hexToNormalized(initialVars[f.key])}"
                oninput="_themeEditorPreview()"
                class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
        </div>`).join('');

    modal.innerHTML = `
        <div class="theme-bg rounded-2xl shadow-2xl w-full max-w-md modal-animate border theme-border flex flex-col" style="max-height:90vh">
            <div class="px-5 py-4 border-b theme-border flex items-center justify-between shrink-0">
                <button onclick="document.getElementById('themeEditorModal').remove(); openThemePicker();" class="p-1 theme-text-secondary hover:theme-text">
                    <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 19l-7-7 7-7"/></svg>
                </button>
                <h3 class="text-base font-semibold theme-text">${isEditing ? (ar ? 'تعديل الثيم' : 'Edit Theme') : (ar ? 'ثيم جديد' : 'New Theme')}</h3>
                <button onclick="_saveThemeEditor('${existingId || ''}')" class="text-sm font-semibold px-3 py-1 rounded-lg bg-blue-500 text-white">${ar ? 'حفظ' : 'Save'}</button>
            </div>
            <div class="flex-1 overflow-y-auto px-5 py-4">
                <!-- Name -->
                <div class="mb-4">
                    <label class="text-xs font-semibold theme-text-secondary uppercase tracking-wider">${ar ? 'اسم الثيم' : 'Theme Name'}</label>
                    <input type="text" id="themeEditorName" value="${defaultName}" maxlength="30"
                        class="mt-1.5 w-full theme-bg-tertiary border theme-border rounded-xl px-3 py-2 text-sm theme-text outline-none focus:border-blue-500">
                </div>

                <!-- Gradient toggle -->
                <div class="flex items-center gap-3 mb-4 p-3 theme-bg-secondary rounded-xl border theme-border">
                    <div class="flex-1">
                        <div class="text-sm font-medium theme-text">${ar ? 'ثيم متدرج' : 'Gradient theme'}</div>
                        <div class="text-xs theme-text-secondary mt-0.5">${ar ? 'خلفية متحركة تغطي التطبيق بالكامل' : 'Animated gradient across the whole app'}</div>
                    </div>
                    <button id="gradientToggleBtn" onclick="_toggleGradientMode()"
                        class="relative w-12 h-7 rounded-full transition-colors shrink-0 ${isGradient ? 'bg-purple-500' : 'bg-gray-400 dark:bg-gray-600'}">
                        <span id="gradientToggleDot" class="absolute top-0.5 w-6 h-6 bg-white rounded-full shadow transition-all duration-200 ${isGradient ? 'right-0.5' : 'left-0.5'}"></span>
                    </button>
                </div>

                <!-- Standard color pickers (hidden when gradient) -->
                <div id="standardColorPickers" class="${isGradient ? 'hidden' : ''} mb-2">
                    <div class="text-xs font-semibold theme-text-secondary uppercase tracking-wider mb-2">${ar ? 'الألوان' : 'Colors'}</div>
                    ${pickerRows}
                </div>

                <!-- Gradient color pickers (hidden when standard) -->
                <div id="gradientColorPickers" class="${isGradient ? '' : 'hidden'} mb-2">
                    <div class="text-xs font-semibold theme-text-secondary uppercase tracking-wider mb-3">${ar ? 'ألوان التدرج' : 'Gradient Colors'}</div>
                    <div class="flex items-center gap-3 py-2.5 border-b theme-border">
                        <label class="flex-1 text-sm theme-text">${ar ? 'اللون ١' : 'Color 1'}</label>
                        <input type="color" id="tep_grad_c1" value="${gradC1}" oninput="_themeEditorPreview()"
                            class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
                    </div>
                    <div class="flex items-center gap-3 py-2.5 border-b theme-border">
                        <label class="flex-1 text-sm theme-text">${ar ? 'اللون ٢' : 'Color 2'}</label>
                        <input type="color" id="tep_grad_c2" value="${gradC2}" oninput="_themeEditorPreview()"
                            class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
                    </div>
                    <div class="flex items-center gap-3 py-2.5 border-b theme-border">
                        <label class="flex-1 text-sm theme-text">${ar ? 'اللون ٣' : 'Color 3'}</label>
                        <input type="color" id="tep_grad_c3" value="${gradC3}" oninput="_themeEditorPreview()"
                            class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
                    </div>
                    <div class="flex items-center gap-3 py-2.5 border-b theme-border">
                        <label class="flex-1 text-sm theme-text">${ar ? 'اللون ٤' : 'Color 4'}</label>
                        <input type="color" id="tep_grad_c4" value="${gradC4}" oninput="_themeEditorPreview()"
                            class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
                    </div>
                    <div class="flex items-center gap-3 py-2.5">
                        <label class="flex-1 text-sm theme-text">${ar ? 'لون التمييز' : 'Accent Color'}</label>
                        <input type="color" id="tep_grad_accent" value="${gradAccent}" oninput="_themeEditorPreview()"
                            class="w-9 h-9 rounded-lg cursor-pointer border-0 p-0.5 theme-bg-tertiary">
                    </div>
                    <p class="text-xs theme-text-secondary mt-2">${ar ? 'يتم توليد باقي الألوان تلقائياً' : 'All other colors are generated automatically'}</p>
                </div>

                <!-- Generated CSS (collapsible) -->
                <details class="mt-4">
                    <summary class="text-xs font-semibold theme-text-secondary uppercase tracking-wider cursor-pointer select-none py-1">${ar ? 'CSS المُوَلَّد' : 'Generated CSS'}</summary>
                    <pre id="themeEditorGeneratedCSS" class="mt-2 text-xs theme-text-secondary theme-bg-secondary rounded-xl p-3 overflow-x-auto whitespace-pre-wrap break-all"></pre>
                </details>
                ${isEditing ? `<button onclick="_deleteCustomTheme('${existingId}')" class="mt-4 w-full py-2 text-sm text-red-500 font-medium">${ar ? 'حذف هذا الثيم' : 'Delete this theme'}</button>` : ''}
            </div>
        </div>`;

    document.body.appendChild(modal);
    modal.addEventListener('click', e => { if (e.target === modal) modal.remove(); });
    // Show generated CSS without touching live app styles
    _themeEditorUpdateGeneratedCSS();
}

function _toggleGradientMode() {
    const btn = document.getElementById('gradientToggleBtn');
    const dot = document.getElementById('gradientToggleDot');
    const standard = document.getElementById('standardColorPickers');
    const gradient = document.getElementById('gradientColorPickers');
    if (!btn) return;
    const isOn = btn.classList.contains('bg-purple-500');
    btn.classList.toggle('bg-purple-500', !isOn);
    btn.classList.toggle('bg-gray-400', isOn);
    dot.classList.toggle('right-0.5', !isOn);
    dot.classList.toggle('left-0.5', isOn);
    standard.classList.toggle('hidden', !isOn);
    gradient.classList.toggle('hidden', isOn);
    _themeEditorUpdateGeneratedCSS();
}

function _isGradientMode() {
    return document.getElementById('gradientToggleBtn')?.classList.contains('bg-purple-500') || false;
}

// Generate a full set of gradient theme vars from four colors + accent
function _generateGradientVars(c1, c2, c3, c4, accent) {
    // Slightly lighter versions of c1 for secondary/tertiary backgrounds
    const lighten = (hex, amt) => '#' + [
        Math.min(255, parseInt(hex.slice(1,3),16)+amt).toString(16).padStart(2,'0'),
        Math.min(255, parseInt(hex.slice(3,5),16)+amt).toString(16).padStart(2,'0'),
        Math.min(255, parseInt(hex.slice(5,7),16)+amt).toString(16).padStart(2,'0')
    ].join('');

    const secondary = lighten(c1, 12);
    const tertiary  = lighten(c1, 24);

    return {
        '--bg-primary':         c1,
        '--bg-secondary':       secondary,
        '--bg-tertiary':        tertiary,
        '--text-primary':       '#e8eaf0',
        '--text-secondary':     '#8892a8',
        '--border-color':       lighten(c1, 18),
        '--accent':             accent,
        '--bg-panel':           _hexToRgba(c1, 0.82),
        '--bg-panel-secondary': _hexToRgba(secondary, 0.82),
        '--sidebar-gradient':   `linear-gradient(160deg,${c1},${c2},${c3},${c4},${c2},${c1})`,
        '--header-gradient':    `linear-gradient(90deg,${c1},${c2},${c3},${c4},${c1})`,
        '--html-gradient':      `linear-gradient(135deg,${c1},${c2},${c3},${c4},${c1},${c3},${c2},${c4})`,
        '--accent-gradient':    `linear-gradient(90deg,${accent},${lighten(accent,30)},${accent})`,
    };
}

// Called only when user changes a color picker — applies live preview to the app
function _themeEditorPreview() {
    const root = document.documentElement;
    const isGrad = _isGradientMode();

    if (isGrad) {
        const c1     = document.getElementById('tep_grad_c1')?.value     || '#0d002a';
        const c2     = document.getElementById('tep_grad_c2')?.value     || '#001a2a';
        const c3     = document.getElementById('tep_grad_c3')?.value     || '#001a1a';
        const c4     = document.getElementById('tep_grad_c4')?.value     || '#0a000d';
        const accent = document.getElementById('tep_grad_accent')?.value || '#00ff9f';
        const vars = _generateGradientVars(c1, c2, c3, c4, accent);
        Object.entries(vars).forEach(([k, v]) => root.style.setProperty(k, v));
        root.classList.add('gradient-theme');
    } else {
        const vars = {};
        THEME_EDITOR_FIELDS.forEach(f => {
            const el = document.getElementById('tep_' + f.key.replace(/--/g,'').replace(/-/g,'_'));
            if (el) vars[f.key] = el.value;
        });
        Object.entries(vars).forEach(([k, v]) => root.style.setProperty(k, v));
        // Do NOT remove gradient-theme class here — let it be managed by selectTheme/applyTheme
    }
    _themeEditorUpdateGeneratedCSS();
}

// Updates only the generated CSS display — safe to call on init without touching live app
function _themeEditorUpdateGeneratedCSS() {
    const isGrad = _isGradientMode();
    let vars;
    if (isGrad) {
        const c1     = document.getElementById('tep_grad_c1')?.value     || '#0d002a';
        const c2     = document.getElementById('tep_grad_c2')?.value     || '#001a2a';
        const c3     = document.getElementById('tep_grad_c3')?.value     || '#001a1a';
        const c4     = document.getElementById('tep_grad_c4')?.value     || '#0a000d';
        const accent = document.getElementById('tep_grad_accent')?.value || '#00ff9f';
        vars = _generateGradientVars(c1, c2, c3, c4, accent);
    } else {
        vars = {};
        THEME_EDITOR_FIELDS.forEach(f => {
            const el = document.getElementById('tep_' + f.key.replace(/--/g,'').replace(/-/g,'_'));
            if (el) vars[f.key] = el.value;
        });
    }
    const cssLines = Object.entries(vars).map(([k, v]) => `    ${k}: ${v};`).join('\n');
    const el = document.getElementById('themeEditorGeneratedCSS');
    if (el) el.textContent = `:root {\n${cssLines}\n}`;
}

function _saveThemeEditor(existingId) {
    const ar = state.language === 'ar';
    const name = document.getElementById('themeEditorName')?.value.trim() || (ar ? 'ثيم جديد' : 'My Theme');
    const isGrad = _isGradientMode();

    let vars, themeObj;

    if (isGrad) {
        const c1     = document.getElementById('tep_grad_c1')?.value     || '#0d002a';
        const c2     = document.getElementById('tep_grad_c2')?.value     || '#001a2a';
        const c3     = document.getElementById('tep_grad_c3')?.value     || '#001a1a';
        const c4     = document.getElementById('tep_grad_c4')?.value     || '#0a000d';
        const accent = document.getElementById('tep_grad_accent')?.value || '#00ff9f';
        vars = _generateGradientVars(c1, c2, c3, c4, accent);
        themeObj = {
            id: existingId || ('custom_' + Date.now()),
            name,
            description: ar ? 'ثيم متدرج مخصص' : 'Custom gradient theme',
            preview: [c1, c3, accent],
            custom: true,
            gradient: true,
            gradC1: c1, gradC2: c2, gradC3: c3, gradC4: c4,
            gradAccent: accent,
            light: { ...vars },
            dark:  { ...vars },
        };
    } else {
        vars = {};
        THEME_EDITOR_FIELDS.forEach(f => {
            const el = document.getElementById('tep_' + f.key.replace(/--/g,'').replace(/-/g,'_'));
            if (el) vars[f.key] = el.value;
        });
        vars['--bg-panel']           = _hexToRgba(vars['--bg-primary'], 0.82);
        vars['--bg-panel-secondary'] = _hexToRgba(vars['--bg-secondary'], 0.82);
        themeObj = {
            id: existingId || ('custom_' + Date.now()),
            name,
            description: ar ? 'ثيم مخصص' : 'Custom theme',
            preview: [vars['--bg-primary'], vars['--bg-secondary'], vars['--accent']],
            custom: true,
            light: { ...vars },
            dark:  { ...vars },
        };
    }

    const themes = loadCustomThemes();
    const existingIdx = themes.findIndex(t => t.id === themeObj.id);
    if (existingIdx >= 0) themes[existingIdx] = themeObj;
    else themes.push(themeObj);
    saveCustomThemes(themes);

    document.getElementById('themeEditorModal')?.remove();
    selectTheme(themeObj.id);
    openThemePicker();
}

function _hexToRgba(hex, alpha) {
    const r = parseInt(hex.slice(1,3), 16);
    const g = parseInt(hex.slice(3,5), 16);
    const b = parseInt(hex.slice(5,7), 16);
    return `rgba(${r},${g},${b},${alpha})`;
}

function _deleteCustomTheme(id) {
    const ar = state.language === 'ar';
    if (!confirm(ar ? 'حذف هذا الثيم؟' : 'Delete this theme?')) return;
    const themes = loadCustomThemes().filter(t => t.id !== id);
    saveCustomThemes(themes);
    if (state.currentTheme === id) { selectTheme('default'); }
    document.getElementById('themeEditorModal')?.remove();
    openThemePicker();
}

// ── Custom CSS Editor ─────────────────────────────────────────────────────

function openCustomCSSEditor() {
    const ar = state.language === 'ar';
    const existing = document.getElementById('customCSSEditorModal');
    if (existing) existing.remove();

    const savedCSS = loadFromStorage(STORAGE_KEYS.CUSTOM_CSS) || '';

    const modal = document.createElement('div');
    modal.id = 'customCSSEditorModal';
    modal.className = 'fixed inset-0 z-[60] flex flex-col theme-bg';

    // Detect if custom CSS is currently active
    const hasCSS = savedCSS.trim().length > 0;

    modal.innerHTML = `
        <div class="flex items-center justify-between px-4 py-4 border-b theme-border shrink-0" style="padding-top:calc(1rem + 22px)">
            <button onclick="document.getElementById('customCSSEditorModal').remove(); openThemePicker();" class="p-2 -ml-2 theme-text-secondary hover:theme-text">
                <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15 19l-7-7 7-7"/></svg>
            </button>
            <div class="text-center">
                <h2 class="text-base font-semibold theme-text">${ar ? 'CSS مخصص' : 'Custom CSS'}</h2>
                <p class="text-[11px] theme-text-secondary">${ar ? 'يُطبَّق فوق أي ثيم' : 'Applied on top of any theme'}</p>
            </div>
            <button onclick="_saveCustomCSSEditor()" class="text-sm font-semibold px-3 py-1.5 rounded-xl bg-blue-500 text-white">${ar ? 'حفظ' : 'Save'}</button>
        </div>

        <!-- Warning strip -->
        <div class="px-4 py-3 border-b theme-border flex items-start gap-2.5 shrink-0 bg-orange-500 bg-opacity-10 border-orange-500 border-opacity-30">
            <svg class="w-4 h-4 text-orange-400 shrink-0 mt-0.5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z"/></svg>
            <p class="text-xs text-orange-300 leading-relaxed">${ar
                ? 'تحذير: CSS الخاطئ قد يكسر واجهة التطبيق بالكامل. إذا حدث ذلك، افتح هذه الشاشة مرة أخرى وامسح كل شيء. للتحكم الكامل، عدّل المشروع مباشرة على GitHub.'
                : 'Warning: bad CSS can break the app completely. If that happens, open this screen again and clear all. For full control, edit the project directly on GitHub.'
            }</p>
        </div>

        <!-- Clear button (only when CSS exists) -->
        ${hasCSS ? `
        <div class="px-4 py-2 border-b theme-border shrink-0 flex items-center justify-between">
            <span class="text-xs theme-text-secondary">${ar ? 'CSS مخصص نشط' : 'Custom CSS is active'}</span>
            <button onclick="_clearCustomCSS()" class="text-xs text-red-500 font-medium px-2 py-1 rounded-lg hover:theme-bg-tertiary transition-colors">${ar ? 'مسح الكل' : 'Clear all'}</button>
        </div>` : ''}

        <!-- Editor -->
        <div class="flex-1 flex flex-col p-4 gap-3 overflow-hidden">
            <textarea id="customCSSTextarea"
                class="flex-1 w-full theme-bg-secondary border theme-border rounded-xl px-3 py-3 text-sm theme-text outline-none focus:border-blue-500 font-mono resize-none"
                placeholder="${ar ? '/* مثال */\n:root {\n    --accent: #ff0090;\n    --bg-primary: #0a0a0f;\n}\n\n.event-card {\n    box-shadow: 0 0 8px rgba(255,0,144,0.3);\n}' : '/* Example */\n:root {\n    --accent: #ff0090;\n    --bg-primary: #0a0a0f;\n}\n\n.event-card {\n    box-shadow: 0 0 8px rgba(255,0,144,0.3);\n}'}"
                spellcheck="false"
                oninput="_previewCustomCSSLive(this.value)"
            >${savedCSS}</textarea>
            <p class="text-[10px] theme-text-secondary text-center shrink-0">${ar ? 'التغييرات تُطبَّق فورًا على واجهة التطبيق' : 'Changes apply to the app UI instantly as you type'}</p>
        </div>`;

    document.body.appendChild(modal);
    // Focus the textarea
    setTimeout(() => document.getElementById('customCSSTextarea')?.focus(), 100);
}

function _previewCustomCSSLive(css) {
    applyCustomCSS(css);
}

function _saveCustomCSSEditor() {
    const css = document.getElementById('customCSSTextarea')?.value || '';
    saveCustomCSS(css);
    document.getElementById('customCSSEditorModal')?.remove();
    openThemePicker();
}

function _clearCustomCSS() {
    const ar = state.language === 'ar';
    if (!confirm(ar ? 'مسح كل CSS المخصص؟' : 'Clear all custom CSS?')) return;
    saveCustomCSS('');
    document.getElementById('customCSSEditorModal')?.remove();
    openThemePicker();
}

function openThemePicker() {
    closeSettings();
    let modal = document.getElementById('themePickerModal');
    if (modal) modal.remove();
    modal = document.createElement('div');
    modal.id = 'themePickerModal';
    modal.className = 'fixed inset-0 modal-backdrop flex items-center justify-center z-50';

    function buildThemeBtn(t, isCustom) {
        const isActive = t.id === state.currentTheme;
        const [c1, c2, c3] = t.preview;
        const borderCls = isActive ? 'border-blue-500' : 'border-gray-200 dark:border-gray-700';
        let preview = '';
        if (t.gradient) {
            preview = '<div class="w-full h-10 rounded-md mb-2" style="background:linear-gradient(135deg,' + c1 + ',' + c2 + ',' + c3 + ')"></div>';
        } else {
            preview = '<div class="flex space-x-1 mb-2">'
                    + '<div class="w-8 h-8 rounded-md" style="background:' + c1 + '"></div>'
                    + '<div class="w-8 h-8 rounded-md" style="background:' + c2 + '"></div>'
                    + '<div class="w-8 h-8 rounded-md" style="background:' + c3 + '"></div>'
                    + '</div>';
        }
        const gradientBadge = t.gradient ? `<span class="text-[9px] uppercase tracking-wider font-bold text-purple-400 mt-0.5 block">${state.language==='ar' ? 'متدرج' : 'Gradient'}</span>` : '';
        const activeDot = isActive ? '<div class="absolute top-2 right-2 w-4 h-4 bg-blue-500 rounded-full flex items-center justify-center"><svg class="w-3 h-3 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="3" d="M5 13l4 4L19 7"></path></svg></div>' : '';
        const arT = THEME_NAMES_AR[t.id];
        const displayName = (state.language === 'ar' && arT) ? arT.name : t.name;
        const displayDesc = (state.language === 'ar' && arT) ? arT.description : t.description;
        const editBtn = isCustom
            ? '<button onclick="event.stopPropagation(); document.getElementById(\'themePickerModal\').remove(); openThemeEditor(\''+t.id+'\');" class="absolute top-2 left-2 w-5 h-5 theme-bg rounded-full flex items-center justify-center opacity-70 hover:opacity-100"><svg class="w-3 h-3 theme-text-secondary" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15.232 5.232l3.536 3.536m-2.036-5.036a2.5 2.5 0 113.536 3.536L6.5 21.036H3v-3.572L16.732 3.732z"/></svg></button>'
            : '';
        return "<button onclick='selectTheme(\"" + t.id + "\")' id='theme-btn-" + t.id + "' class='relative p-3 rounded-xl border-2 text-left transition-all hover:scale-105 " + borderCls + "'>"
             + preview
             + '<div class="font-semibold text-sm">' + displayName + '</div>'
             + '<div class="text-xs theme-text-secondary mt-0.5">' + displayDesc + '</div>'
             + gradientBadge
             + activeDot
             + editBtn
             + '</button>';
    }

    const standardThemes = THEMES.filter(function(t) { return !t.gradient; });
    const gradientThemes  = THEMES.filter(function(t) { return !!t.gradient; });
    const customThemes    = loadCustomThemes();

    const sectionHeader = `<div class="col-span-2 sm:col-span-3 text-xs font-semibold theme-text-secondary uppercase tracking-wider mt-1 mb-1">${state.language==='ar' ? 'ثيمات قياسية' : 'Standard'}</div>`;
    const gradHeader    = `<div class="col-span-2 sm:col-span-3 text-xs font-semibold theme-text-secondary uppercase tracking-wider mt-3 mb-1 border-t theme-border pt-3">${state.language==='ar' ? 'ثيمات متدرجة' : 'Gradient Themes'}</div>`;

    let customSection = '';
    if (customThemes.length > 0) {
        customSection = `<div class="col-span-2 sm:col-span-3 text-xs font-semibold theme-text-secondary uppercase tracking-wider mt-3 mb-1 border-t theme-border pt-3">${state.language==='ar' ? 'ثيماتي' : 'My Themes'}</div>`
            + customThemes.map(ct => buildThemeBtn(ct, true)).join('');
    }

    const createBtn = `<div class="col-span-2 sm:col-span-3 mt-3 pt-3 border-t theme-border">
        <button onclick="document.getElementById('themePickerModal').remove(); openThemeEditor(null);"
            class="w-full py-2.5 rounded-xl border-2 border-dashed theme-border flex items-center justify-center gap-2 text-sm theme-text-secondary hover:theme-text hover:border-blue-500 transition-colors">
            <svg class="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 4v16m8-8H4"/></svg>
            ${state.language==='ar' ? 'إنشاء ثيم جديد' : 'Create new theme'}
        </button>
    </div>`;

    const grid = sectionHeader + standardThemes.map(t => buildThemeBtn(t, false)).join('') + gradHeader + gradientThemes.map(t => buildThemeBtn(t, false)).join('') + customSection + createBtn;

    modal.innerHTML = `
        <div class="theme-bg rounded-2xl shadow-2xl w-full max-w-xl modal-animate border theme-border flex flex-col" style="max-height:90vh">
            <div class="px-6 py-4 border-b theme-border flex items-center justify-between shrink-0">
                <div>
                    <h3 class="text-lg font-semibold">${t('appearance')}</h3>
                    <p class="text-xs theme-text-secondary mt-0.5">${state.language==='ar' ? 'اختر ثيماً لتقويمك' : 'Choose a theme for your calendar'}</p>
                </div>
                <button onclick="closeThemePicker()" class="theme-text-secondary hover:theme-text transition-colors p-1">
                    <svg class="w-5 h-5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12"></path></svg>
                </button>
            </div>
            <div class="p-6 overflow-y-auto flex-1">
                <div class="grid grid-cols-2 sm:grid-cols-3 gap-3 mb-6" id="themeGrid">${grid}</div>
            </div>
            <div class="px-6 py-4 border-t theme-border flex items-center justify-between shrink-0">
                <div class="flex items-center gap-2">
                    <div class="flex items-center space-x-3">
                        <span class="text-sm font-medium">${state.language==='ar' ? 'الوضع' : 'Mode'}</span>
                        <button onclick="toggleTheme()" class="flex items-center space-x-2 px-3 py-1.5 rounded-lg border theme-border hover:theme-bg-tertiary transition-colors">
                            <div class="w-8 h-4 bg-gray-200 dark:bg-gray-700 rounded-full relative">
                                <div id="themeToggleDot" class="absolute left-0.5 top-0.5 w-3 h-3 bg-white rounded-full transition-transform ${state.isDarkMode ? 'translate-x-4' : 'translate-x-0'}"></div>
                            </div>
                            <span class="text-sm" id="themeText">${state.isDarkMode ? (state.language==='ar' ? 'الوضع الفاتح' : 'Light Mode') : (state.language==='ar' ? 'الوضع الداكن' : 'Dark Mode')}</span>
                        </button>
                    </div>
                    <button onclick="closeThemePicker(); openCustomCSSEditor();"
                        class="flex items-center gap-1.5 px-3 py-1.5 rounded-lg border theme-border hover:theme-bg-tertiary transition-colors text-sm theme-text-secondary ${loadFromStorage(STORAGE_KEYS.CUSTOM_CSS) ? 'border-blue-500 text-blue-500' : ''}">
                        <svg class="w-3.5 h-3.5" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M10 20l4-16m4 4l4 4-4 4M6 16l-4-4 4-4"/></svg>
                        CSS
                    </button>
                </div>
                <button onclick="closeThemePicker()" class="px-4 py-2 bg-blue-500 hover:bg-blue-600 text-white rounded-lg text-sm font-medium transition-colors">${state.language==='ar' ? 'تم' : 'Done'}</button>
            </div>
        </div>`;

    document.body.appendChild(modal);
    modal.addEventListener('click', e => { if (e.target === modal) closeThemePicker(); });
}

function selectTheme(themeId) {
    const mode = state.isDarkMode ? 'dark' : 'light';
    applyTheme(themeId, mode);
    saveTheme();
    renderCurrentView();
    document.querySelectorAll('[id^="theme-btn-"]').forEach(btn => {
        const id = btn.id.replace('theme-btn-', '');
        btn.classList.toggle('border-blue-500', id === themeId);
        btn.classList.toggle('theme-border', id !== themeId);
        // Update checkmark
        const check = btn.querySelector('.bg-blue-500.rounded-full');
        if (id === themeId && !check) {
            const chk = document.createElement('div');
            chk.className = 'absolute top-2 right-2 w-4 h-4 bg-blue-500 rounded-full flex items-center justify-center';
            chk.innerHTML = '<svg class="w-3 h-3 text-white" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="3" d="M5 13l4 4L19 7"></path></svg>';
            btn.appendChild(chk);
        } else if (id !== themeId && check) {
            check.remove();
        }
    });
}

function closeThemePicker() {
    $('themePickerModal')?.remove();
}

function checkSystemTheme() {
    if (window.matchMedia?.('(prefers-color-scheme: dark)').matches) applyTheme('default', 'dark');
}

function toggleTheme() {
    const theme = THEMES.find(t => t.id === (state.currentTheme || 'default'));
    if (theme?.gradient && state.isDarkMode) {
        const toast = document.createElement('div');
        toast.className = 'fixed top-20 left-1/2 -translate-x-1/2 bg-gray-900 text-white text-sm font-medium px-5 py-3 rounded-full shadow-xl z-[400] flex items-center gap-2.5 pointer-events-none';
        toast.innerHTML = '<svg class="w-4 h-4 text-amber-400 flex-shrink-0" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M12 9v2m0 4h.01M10.29 3.86L1.82 18a2 2 0 001.71 3h16.94a2 2 0 001.71-3L13.71 3.86a2 2 0 00-3.42 0z"/></svg><span>' + (state.language==='ar' ? 'الثيمات المتدرجة للوضع الداكن فقط. يرجى التبديل لثيم عادي أولاً.' : 'Gradient themes are dark-only. Switch to a standard theme first.') + '</span>';
        document.body.appendChild(toast);
        setTimeout(() => { toast.style.transition='opacity 0.3s'; toast.style.opacity='0'; setTimeout(()=>toast.remove(),300); }, 2500);
        return;
    }
    applyTheme(state.currentTheme || 'default', state.isDarkMode ? 'light' : 'dark');
    saveTheme();
}

// CALENDAR MANAGEMENT

function renderCalendarList() {
    const list = document.getElementById('calendarList');
    if (!list) return;
    list.innerHTML = '';
    state.calendars.forEach(calendar => {
        const isActive = state.activeCalendars.includes(calendar.id);
        const colorObj = CALENDAR_COLORS.find(c => c.id === calendar.color) || CALENDAR_COLORS[0];
        const div = document.createElement('div');
        div.className = `sidebar-item group flex items-center px-3 py-2 rounded-lg cursor-pointer transition-all ${isActive ? 'active' : ''}`;
        div.dataset.calendarId = calendar.id;
        div.addEventListener('contextmenu', (e) => { e.preventDefault(); openCalendarEditModal(calendar.id); });
        div.onclick = (e) => { if (!e.target.closest('.calendar-actions')) toggleCalendar(calendar.id); };
        div.innerHTML = `
            <span class="color-dot ${colorObj.bg}" title="${colorObj.name}"></span>
            <span class="text-sm flex-1 truncate">${calendar.name}</span>
            <div class="calendar-actions opacity-0 group-hover:opacity-100 transition-opacity flex items-center space-x-1 ml-2">
                <button onclick="event.stopPropagation(); openCalendarEditModal('${calendar.id}')" class="p-1 hover:theme-bg-tertiary rounded transition-colors" title="Edit ${calendar.name}">
                    <svg class="w-3 h-3 theme-text-secondary" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M15.232 5.232l3.536 3.536m-2.036-5.036a2.5 2.5 0 113.536 3.536L6.5 21.036H3v-3.572L16.732 3.732z"></path></svg>
                </button>
            </div>
            <svg class="w-4 h-4 ml-auto check-icon ${isActive ? 'opacity-100' : 'opacity-0'}" fill="none" stroke="currentColor" viewBox="0 0 24 24"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M5 13l4 4L19 7"></path></svg>
        `;
        list.appendChild(div);
    });
}

function toggleCalendar(calendarId) {
    const index = state.activeCalendars.indexOf(calendarId);
    if (index > -1) {
        if (state.activeCalendars.length > 1) state.activeCalendars.splice(index, 1);
    } else {
        state.activeCalendars.push(calendarId);
    }
    saveToStorage(STORAGE_KEYS.CALENDARS(state.currentUser) + '_active', state.activeCalendars);
    renderCalendarList();
    renderCurrentView();
}

function addNewCalendar() {
    const modal = document.getElementById('addCalendarModal');
    if (!modal) return;
    const input = document.getElementById('newCalendarName');
    if (input) input.value = '';

    // Build color picker
    const picker = document.getElementById('newCalendarColorPicker');
    if (picker) {
        picker.innerHTML = '';
        const defaultColor = CALENDAR_COLORS[Math.floor(Math.random() * CALENDAR_COLORS.length)].id;
        CALENDAR_COLORS.forEach(color => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = `w-8 h-8 rounded-full ${color.bg} transition-transform hover:scale-110 ${color.id === defaultColor ? 'ring-2 ring-offset-2 ring-gray-400 dark:ring-gray-600' : ''}`;
            btn.title = color.name;
            btn.dataset.colorId = color.id;
            btn.onclick = () => {
                picker.querySelectorAll('button').forEach(b => b.classList.remove('ring-2', 'ring-offset-2', 'ring-gray-400', 'dark:ring-gray-600'));
                btn.classList.add('ring-2', 'ring-offset-2', 'ring-gray-400', 'dark:ring-gray-600');
            };
            picker.appendChild(btn);
        });
    }

    showEl('addCalendarModal');
    setTimeout(() => input?.focus(), 50);
    modal.addEventListener('click', e => { if (e.target === modal) closeAddCalendarModal(); }, { once: true });
}

function closeAddCalendarModal() { hideEl('addCalendarModal'); }

function confirmAddCalendar() {
    const nameInput = document.getElementById('newCalendarName');
    const name = nameInput?.value?.trim();
    if (!name) { nameInput?.focus(); return; }

    const selectedBtn = document.querySelector('#newCalendarColorPicker button.ring-2');
    const colorId = selectedBtn ? selectedBtn.dataset.colorId : CALENDAR_COLORS[0].id;
    const id = 'cal_' + Date.now();
    const newCalendar = { id, name, color: colorId };
    state.calendars.push(newCalendar);
    state.activeCalendars.push(id);
    saveCalendars();
    saveToStorage(STORAGE_KEYS.CALENDARS(state.currentUser) + '_active', state.activeCalendars);
    renderCalendarList();
    renderCurrentView();
    closeAddCalendarModal();
}

function openCalendarEditModal(calendarId) {
    const calendar = state.calendars.find(c => c.id === calendarId);
    if (!calendar) return;
    state.editingCalendarId = calendarId;
    const nameInput = document.getElementById('editCalendarName');
    if (nameInput) nameInput.value = calendar.name;
    const colorPicker = document.getElementById('colorPicker');
    if (colorPicker) {
        colorPicker.innerHTML = '';
        CALENDAR_COLORS.forEach(color => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = `w-8 h-8 rounded-full ${color.bg} ${calendar.color === color.id ? 'ring-2 ring-offset-2 ring-gray-400 dark:ring-gray-600' : ''} transition-transform hover:scale-110`;
            btn.title = color.name;
            btn.dataset.colorId = color.id;
            btn.onclick = () => selectCalendarColor(color.id);
            colorPicker.appendChild(btn);
        });
    }
    const modal = document.getElementById('calendarEditModal');
    showEl('calendarEditModal');
}

function selectCalendarColor(colorId) {
    document.querySelectorAll('#colorPicker button').forEach(btn => {
        btn.classList.toggle('ring-2', btn.dataset.colorId === colorId);
        btn.classList.toggle('ring-offset-2', btn.dataset.colorId === colorId);
        btn.classList.toggle('ring-gray-400', btn.dataset.colorId === colorId);
        btn.classList.toggle('dark:ring-gray-600', btn.dataset.colorId === colorId);
    });
}

function saveCalendarEdit() {
    const calendar = state.calendars.find(c => c.id === state.editingCalendarId);
    if (!calendar) return;
    const newName = document.getElementById('editCalendarName')?.value?.trim();
    if (!newName) { alert('Calendar name cannot be empty'); return; }
    const selectedColorBtn = document.querySelector('#colorPicker button.ring-2');
    calendar.name = newName;
    calendar.color = selectedColorBtn ? selectedColorBtn.dataset.colorId : calendar.color;
    saveCalendars(); renderCalendarList(); renderCurrentView(); closeCalendarEditModal();
}

function deleteCalendar() {
    const calendar = state.calendars.find(c => c.id === state.editingCalendarId);
    if (!calendar) return;
    const defaultIds = ['personal', 'work', 'reminders'];
    if (defaultIds.includes(calendar.id)) {
        alert(`Cannot delete the "${calendar.name}" calendar. You can rename it or change its color instead.`); return;
    }
    if (!confirm(`Delete "${calendar.name}" calendar? All events in this calendar will also be deleted. This cannot be undone.`)) return;
    state.calendars = state.calendars.filter(c => c.id !== state.editingCalendarId);
    state.activeCalendars = state.activeCalendars.filter(id => id !== state.editingCalendarId);
    events = events.filter(e => e.calendar !== state.editingCalendarId);
    saveCalendars(); saveEvents();
    saveToStorage(STORAGE_KEYS.CALENDARS(state.currentUser) + '_active', state.activeCalendars);
    renderCalendarList(); renderCurrentView(); closeCalendarEditModal();
}

function closeCalendarEditModal() {
    hideEl('calendarEditModal');
    state.editingCalendarId = null;
}

