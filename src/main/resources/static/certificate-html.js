const certificate = document.getElementById('certificate');
const canvasViewport = document.getElementById('canvasViewport');
const workspace = document.querySelector('.workspace');
const backgroundInput = document.getElementById('backgroundInput');
const documentName = document.getElementById('documentName');
const saveStatus = document.getElementById('saveStatus');
const saveTemplate = document.getElementById('saveTemplate');
const savedTemplateList = document.getElementById('savedTemplateList');
const newTemplate = document.getElementById('newTemplate');
const loadTemplateButton = document.getElementById('loadTemplateButton');
const deleteTemplateButton = document.getElementById('deleteTemplateButton');
const matchBackgroundSize = document.getElementById('matchBackgroundSize');
const pagePreset = document.getElementById('pagePreset');
const pageWidth = document.getElementById('pageWidth');
const pageHeight = document.getElementById('pageHeight');
const pageBackgroundColor = document.getElementById('pageBackgroundColor');
const applyPageSize = document.getElementById('applyPageSize');
const undoAction = document.getElementById('undoAction');
const redoAction = document.getElementById('redoAction');
const addText = document.getElementById('addText');
const addCover = document.getElementById('addCover');
const addLine = document.getElementById('addLine');
const addEllipse = document.getElementById('addEllipse');
const addTriangle = document.getElementById('addTriangle');
const addImage = document.getElementById('addImage');
const addImagePlaceholder = document.getElementById('addImagePlaceholder');
const deleteSelected = document.getElementById('deleteSelected');
const copySelected = document.getElementById('copySelected');
const duplicateSelectedButton = document.getElementById('duplicateSelectedButton');
const groupSelected = document.getElementById('groupSelected');
const ungroupSelected = document.getElementById('ungroupSelected');
const toggleGroupLock = document.getElementById('toggleGroupLock');
const selectedPanel = document.getElementById('selectedPanel');
const fontFamily = document.getElementById('fontFamily');
const fontSize = document.getElementById('fontSize');
const lineHeight = document.getElementById('lineHeight');
const textColor = document.getElementById('textColor');
const fillColor = document.getElementById('fillColor');
const highlightColor = document.getElementById('highlightColor');
const imageVariableRow = document.getElementById('imageVariableRow');
const imageVariableKey = document.getElementById('imageVariableKey');
const elementRotation = document.getElementById('elementRotation');
const elementOpacity = document.getElementById('elementOpacity');
const cornerRadius = document.getElementById('cornerRadius');
const outlineEnabled = document.getElementById('outlineEnabled');
const outlineColor = document.getElementById('outlineColor');
const outlineWidth = document.getElementById('outlineWidth');
const textAlign = document.getElementById('textAlign');
const verticalAlign = document.getElementById('verticalAlign');
const exportPng = document.getElementById('exportPng');
const exportPdf = document.getElementById('exportPdf');
const exportJson = document.getElementById('exportJson');
const copyJson = document.getElementById('copyJson');
const importJsonButton = document.getElementById('importJsonButton');
const importJsonInput = document.getElementById('importJsonInput');
const pasteJson = document.getElementById('pasteJson');
const generateApiPdf = document.getElementById('generateApiPdf');
const applyHighlight = document.getElementById('applyHighlight');
const variablePanel = document.getElementById('variablePanel');
const contextMenu = document.getElementById('contextMenu');
const canvasZoom = document.getElementById('canvasZoom');
const zoomValue = document.getElementById('zoomValue');
const fitCanvas = document.getElementById('fitCanvas');
const busyOverlay = document.getElementById('busyOverlay');
const busyMessage = document.getElementById('busyMessage');

if (window['pdfjs-dist/build/pdf']) {
    window.pdfjsLib = window['pdfjs-dist/build/pdf'];
}
if (window.pdfjsLib) {
    pdfjsLib.GlobalWorkerOptions.workerSrc = 'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';
}

let selected = null;
const selectedFields = new Set();
let serial = 1;
let groupSerial = 1;
let copiedElement = null;
let backgroundDataUrl = '';
let verticalGuide = null;
let horizontalGuide = null;
let marquee = null;
let selectionBox = null;
let loadingTemplate = false;
let autosaveTimer = null;
let historyTimer = null;
let restoringHistory = false;
let savedTextRange = null;
let contextPastePoint = null;
let contextActionFields = [];
let suppressHistoryMutations = false;
let manualCanvasScale = null;
let currentTemplateId = null;
let documentDirty = false;
let serverSaveTimer = null;
let suppressDocumentDirty = false;
const autosaveKey = 'certificate-html-template-draft';
const undoStack = [];
const redoStack = [];
const maxHistory = 80;
let committedHistorySnapshot = null;
const imageResolveTimers = new Map();
const canvasSize = { width: 1123, height: 794 };
const variableValues = {};

document.querySelectorAll('.html-field').forEach(prepareField);
bindControls();
window.lucide?.createIcons();
renderVariableInputs();
updatePreviewText();
startAutosave();
startResponsiveCanvas();
refreshSavedTemplates();
resetHistory();

function startResponsiveCanvas() {
    const resize = () => requestAnimationFrame(fitCanvasToWorkspace);
    if (window.ResizeObserver) {
        new ResizeObserver(resize).observe(workspace);
    } else {
        window.addEventListener('resize', resize);
    }
    fitCanvasToWorkspace();
}

function fitCanvasToWorkspace() {
    const styles = getComputedStyle(workspace);
    const horizontalPadding = parseFloat(styles.paddingLeft || '0') + parseFloat(styles.paddingRight || '0');
    const availableWidth = Math.max(1, workspace.clientWidth - horizontalPadding);
    const fitScale = Math.min(1, availableWidth / canvasSize.width);
    const scale = manualCanvasScale || fitScale;
    certificate.style.transform = `scale(${scale})`;
    canvasViewport.style.width = `${canvasSize.width * scale}px`;
    canvasViewport.style.height = `${canvasSize.height * scale}px`;
    canvasViewport.dataset.scale = String(scale);
    canvasZoom.value = String(Math.round(scale * 100));
    zoomValue.value = `${Math.round(scale * 100)}%`;
}

function setCanvasSize(width, height, options = {}) {
    const next = normalizeCanvasSize(width, height);
    const previousWidth = canvasSize.width;
    const scaleContent = options.scaleContent !== false;
    canvasSize.width = next.width;
    canvasSize.height = next.height;
    certificate.style.width = `${next.width}px`;
    certificate.style.height = `${next.height}px`;
    pageWidth.value = next.width;
    pageHeight.value = next.height;
    syncPagePreset();

    if (scaleContent && previousWidth > 0 && previousWidth !== next.width) {
        const ratio = next.width / previousWidth;
        document.querySelectorAll('.html-field').forEach(field => {
            if (field.dataset.kind === 'text') {
                const size = parseFloat(field.style.fontSize || getComputedStyle(field).fontSize);
                if (Number.isFinite(size)) field.style.fontSize = `${Math.max(6, size * ratio)}px`;
            }
            const borderWidth = parseFloat(field.style.borderWidth || '0');
            if (borderWidth > 0) field.style.borderWidth = `${Math.max(1, borderWidth * ratio)}px`;
        });
    }

    fitCanvasToWorkspace();
    updateSelectionBox();
    if (options.record !== false) recordHistory();
}

function normalizeCanvasSize(width, height) {
    let nextWidth = Math.max(200, Number(width) || canvasSize.width);
    let nextHeight = Math.max(200, Number(height) || canvasSize.height);
    const maxEdge = Math.max(nextWidth, nextHeight);
    if (maxEdge > 6000) {
        const ratio = 6000 / maxEdge;
        nextWidth *= ratio;
        nextHeight *= ratio;
    }
    return {
        width: Math.round(nextWidth),
        height: Math.round(nextHeight)
    };
}

function syncPagePreset() {
    const value = `${canvasSize.width}x${canvasSize.height}`;
    pagePreset.value = [...pagePreset.options].some(option => option.value === value) ? value : 'custom';
}

function bindControls() {
    undoAction.addEventListener('click', undoChange);
    redoAction.addEventListener('click', redoChange);
    saveTemplate.addEventListener('click', () => saveCurrentTemplate());
    documentName.addEventListener('input', markDocumentDirty);
    newTemplate.addEventListener('click', createNewTemplate);
    loadTemplateButton.addEventListener('click', loadSelectedTemplate);
    deleteTemplateButton.addEventListener('click', deleteSelectedTemplate);

    backgroundInput.addEventListener('change', async () => {
        const file = backgroundInput.files[0];
        if (!file) return;
        await runWithBusy({
            message: file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')
                ? 'Loading PDF background...'
                : 'Loading background image...'
        }, async () => {
            const background = file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf')
                ? await pdfFirstPageToBackground(file)
                : await imageFileToBackground(file);
            backgroundDataUrl = background.dataUrl;
            certificate.style.backgroundImage = `url("${background.dataUrl}")`;
            certificate.classList.add('has-bg');
            if (matchBackgroundSize.checked) {
                setCanvasSize(background.width, background.height, { scaleContent: true, record: false });
            }
            recordHistory();
        }).catch(error => {
            alert(`Could not load background: ${error.message}`);
        });
    });

    pagePreset.addEventListener('change', () => {
        if (pagePreset.value === 'custom') return;
        const [width, height] = pagePreset.value.split('x').map(Number);
        pageWidth.value = width;
        pageHeight.value = height;
    });

    applyPageSize.addEventListener('click', () => {
        setCanvasSize(pageWidth.value, pageHeight.value, { scaleContent: true });
    });

    pageBackgroundColor.addEventListener('input', () => {
        certificate.style.backgroundColor = pageBackgroundColor.value;
        recordHistory();
    });

    addText.addEventListener('click', () => {
        const field = document.createElement('div');
        field.className = 'html-field';
        field.dataset.kind = 'text';
        field.dataset.outline = 'false';
        field.innerHTML = `{{field_${serial++}}}`;
        Object.assign(field.style, {
            left: '36%',
            top: '38%',
            width: '28%',
            height: '6%',
            fontSize: '20px',
            lineHeight: '1.16',
            textAlign: 'center',
            justifyContent: 'center',
            fontFamily: 'Inter',
            color: '#111827',
            borderColor: '#7c3aed',
            borderWidth: '0',
            borderStyle: 'none'
        });
        certificate.appendChild(field);
        prepareField(field);
        selectField(field);
        getTextContent(field)?.focus();
    });

    addCover.addEventListener('click', () => {
        const field = document.createElement('div');
        field.className = 'html-field html-cover';
        field.dataset.kind = 'rect';
        field.dataset.outline = 'false';
        field.contentEditable = 'false';
        Object.assign(field.style, {
            left: '35%',
            top: '45%',
            width: '30%',
            height: '6%',
            backgroundColor: '#ffffff',
            borderColor: '#7c3aed',
            borderWidth: '0',
            borderStyle: 'none'
        });
        certificate.appendChild(field);
        prepareField(field);
        selectField(field);
    });

    addLine.addEventListener('click', () => createShape('line'));
    addEllipse.addEventListener('click', () => createShape('ellipse'));
    addTriangle.addEventListener('click', () => createShape('triangle'));

    addImage.addEventListener('click', async () => {
        const input = document.createElement('input');
        input.type = 'file';
        input.accept = 'image/*';
        input.onchange = async () => {
            const file = input.files[0];
            if (!file) return;
            const field = document.createElement('div');
            field.className = 'html-field html-image';
            field.dataset.kind = 'image';
            field.dataset.outline = 'false';
            field.contentEditable = 'false';
            field.innerHTML = `<img src="${await fileToDataUrl(file)}" alt="">`;
            Object.assign(field.style, {
                left: '8%',
                top: '8%',
                width: '14%',
                height: '16%',
                borderColor: '#0f766e',
                borderWidth: '0',
                borderStyle: 'none'
            });
            certificate.appendChild(field);
            prepareField(field);
            selectField(field);
        };
        input.click();
    });

    addImagePlaceholder.addEventListener('click', () => {
        const key = prompt('Image variable key', `image_${serial++}`);
        if (!key) return;
        const field = document.createElement('div');
        field.className = 'html-field html-image html-image-placeholder';
        field.dataset.kind = 'image-placeholder';
        field.dataset.variable = normalizeKey(key);
        field.dataset.outline = 'false';
        field.contentEditable = 'false';
        field.innerHTML = `<span>{{${field.dataset.variable}}}</span>`;
        Object.assign(field.style, {
            left: '8%',
            top: '8%',
            width: '14%',
            height: '16%',
            borderColor: '#0f766e',
            borderWidth: '0',
            borderStyle: 'none'
        });
        certificate.appendChild(field);
        prepareField(field);
        selectField(field);
        renderVariableInputs();
    });

    deleteSelected.addEventListener('click', () => {
        deleteCurrent();
    });
    copySelected.addEventListener('click', () => copySelectedElements());
    duplicateSelectedButton.addEventListener('click', () => duplicateSelected());

    groupSelected.addEventListener('click', groupCurrentSelection);
    ungroupSelected.addEventListener('click', ungroupCurrentSelection);
    toggleGroupLock.addEventListener('click', toggleCurrentGroupLock);

    fontFamily.addEventListener('change', () => {
        if (!selected || selected.dataset.kind !== 'text') return;
        selected.style.fontFamily = fontFamily.value;
        recordHistory();
    });

    fontSize.addEventListener('input', () => {
        if (!selected || selected.dataset.kind !== 'text') return;
        selected.style.fontSize = `${fontSize.value}px`;
    });

    lineHeight.addEventListener('input', () => {
        if (!selected || selected.dataset.kind !== 'text') return;
        selected.style.lineHeight = lineHeight.value;
    });

    textColor.addEventListener('input', () => {
        if (!selected) return;
        selected.style.color = textColor.value;
    });

    fillColor.addEventListener('input', () => {
        if (!selected) return;
        selected.style.backgroundColor = fillColor.value;
    });

    outlineColor.addEventListener('input', () => {
        if (!selected) return;
        selected.style.borderColor = outlineColor.value;
    });

    outlineEnabled.addEventListener('change', () => {
        if (!selected) return;
        selected.dataset.outline = outlineEnabled.checked ? 'true' : 'false';
        selected.style.borderStyle = outlineEnabled.checked ? 'solid' : 'none';
        selected.style.borderWidth = outlineEnabled.checked ? `${outlineWidth.value || 1}px` : '0';
    });

    outlineWidth.addEventListener('input', () => {
        if (!selected) return;
        const enabled = Number(outlineWidth.value) > 0;
        selected.dataset.outline = enabled ? 'true' : 'false';
        outlineEnabled.checked = enabled;
        selected.style.borderWidth = enabled ? `${outlineWidth.value}px` : '0';
        selected.style.borderStyle = enabled ? 'solid' : 'none';
    });

    imageVariableKey.addEventListener('input', () => {
        if (!selected || selected.dataset.kind !== 'image-placeholder') return;
        selected.dataset.variable = normalizeKey(imageVariableKey.value);
        selected.querySelector('span').textContent = `{{${selected.dataset.variable}}}`;
        renderVariableInputs();
    });

    elementRotation.addEventListener('input', () => {
        if (!selected) return;
        const rotation = Number(elementRotation.value) || 0;
        selected.dataset.rotation = String(rotation);
        selected.style.transform = `rotate(${rotation}deg)`;
        updateSelectionBox();
    });

    elementOpacity.addEventListener('input', () => {
        if (!selected) return;
        selected.style.opacity = String(Math.max(0, Math.min(100, Number(elementOpacity.value))) / 100);
    });

    cornerRadius.addEventListener('input', () => {
        if (!selected) return;
        selected.style.borderRadius = `${Math.max(0, Number(cornerRadius.value) || 0)}px`;
    });

    textAlign.addEventListener('change', () => {
        if (!selected) return;
        selected.style.textAlign = textAlign.value;
        recordHistory();
    });

    verticalAlign.addEventListener('change', () => {
        if (!selected || selected.dataset.kind !== 'text') return;
        selected.dataset.verticalAlign = verticalAlign.value;
        selected.style.justifyContent = cssJustify(verticalAlign.value);
        recordHistory();
    });

    document.querySelectorAll('[data-command]').forEach(button => {
        button.addEventListener('mousedown', event => event.preventDefault());
        button.addEventListener('click', () => {
            if (!selected || selected.dataset.kind !== 'text') return;
            restoreTextSelection();
            document.execCommand(button.dataset.command, false, null);
            selected.dataset.template = cleanFieldHtml(selected);
            renderVariableInputs();
            updateFormatState();
            recordHistory();
        });
    });

    document.querySelectorAll('[data-transform]').forEach(button => {
        button.addEventListener('mousedown', event => event.preventDefault());
        button.addEventListener('click', () => {
            if (!selected || selected.dataset.kind !== 'text') return;
            applyCaseTransform(button.dataset.transform);
            updateFormatState();
            recordHistory();
        });
    });

    applyHighlight.addEventListener('mousedown', event => event.preventDefault());
    applyHighlight.addEventListener('click', () => {
        if (!selected || selected.dataset.kind !== 'text') return;
        restoreTextSelection();
        document.execCommand('backColor', false, highlightColor.value);
        selected.dataset.template = cleanFieldHtml(selected);
        updateFormatState();
        recordHistory();
    });

    exportPng.addEventListener('click', () => exportImage('png'));
    exportPdf.addEventListener('click', () => exportImage('pdf'));
    exportJson.addEventListener('click', () => runWithBusy({ button: exportJson, buttonText: 'Exporting', status: 'Preparing JSON...', restoreStatus: true }, async () => {
        downloadUrl(`data:application/json;charset=utf-8,${encodeURIComponent(JSON.stringify(serializeTemplate({ rawValues: true }), null, 2))}`, 'certificate-template.json');
    }));
    copyJson.addEventListener('click', copyTemplateJson);
    importJsonButton.addEventListener('click', () => importJsonInput.click());
    importJsonInput.addEventListener('change', importTemplateFile);
    pasteJson.addEventListener('click', pasteTemplateJson);
    generateApiPdf.addEventListener('click', generateFromApi);
    canvasZoom.addEventListener('input', () => {
        manualCanvasScale = Number(canvasZoom.value) / 100;
        fitCanvasToWorkspace();
    });
    fitCanvas.addEventListener('click', () => {
        manualCanvasScale = null;
        fitCanvasToWorkspace();
    });

    document.addEventListener('pointerdown', event => {
        if (!event.target.closest('.html-field') && !event.target.closest('.side') && !event.target.closest('.selection-box')) {
            selectField(null);
        }
        if (!event.target.closest('.context-menu')) {
            hideContextMenu();
        }
    });

    certificate.addEventListener('contextmenu', event => {
        if (event.target.closest('.html-field') || event.target.closest('.selection-box')) return;
        event.preventDefault();
        selectField(null);
        showContextMenu(event.clientX, event.clientY);
    });

    certificate.addEventListener('pointerdown', event => {
        if (event.button !== 0 || event.target.closest('.html-field') || event.target.closest('.selection-box') || event.target.closest('.resize-handle') || event.target.closest('.drag-handle')) return;
        event.preventDefault();
        startMarqueeSelection(event);
    });

    document.addEventListener('keydown', event => {
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'z' && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            event.preventDefault();
            if (event.shiftKey) redoChange();
            else undoChange();
            return;
        }
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'y' && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            event.preventDefault();
            redoChange();
            return;
        }
        if ((event.key === 'Delete' || event.key === 'Backspace') && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            deleteCurrent();
        }
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'd') {
            event.preventDefault();
            duplicateSelected();
        }
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'c' && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            event.preventDefault();
            copySelectedElements();
        }
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'v' && copiedElement && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            event.preventDefault();
            pasteCopiedElements();
        }
        if (['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key) && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            event.preventDefault();
            nudgeSelection(event.key, event.shiftKey ? 10 : 1);
        }
    });

    contextMenu.querySelectorAll('[data-action]').forEach(button => {
        button.addEventListener('pointerdown', event => {
            event.preventDefault();
            event.stopPropagation();
        });
        button.addEventListener('click', event => {
            event.preventDefault();
            event.stopPropagation();
            runContextAction(button.dataset.action, contextActionFields);
            hideContextMenu();
        });
    });

    document.querySelectorAll('[data-tool]').forEach(button => {
        button.addEventListener('dragstart', event => {
            event.dataTransfer.setData('text/plain', button.dataset.tool);
            event.dataTransfer.effectAllowed = 'copy';
        });
    });

    certificate.addEventListener('dragover', event => {
        if (!event.dataTransfer.types.includes('text/plain')) return;
        event.preventDefault();
        event.dataTransfer.dropEffect = 'copy';
    });

    certificate.addEventListener('drop', event => {
        const tool = event.dataTransfer.getData('text/plain');
        if (!tool) return;
        event.preventDefault();
        const point = pointInCertificate(event.clientX, event.clientY);
        createToolAt(tool, point.x, point.y);
    });

    document.addEventListener('selectionchange', saveCurrentTextSelection);
}

function prepareField(field) {
    if (field.dataset.kind === 'text') {
        ensureTextContent(field);
    }
    if (!field.querySelector('.drag-handle')) {
        const drag = document.createElement('span');
        drag.className = 'drag-handle';
        field.appendChild(drag);
    }
    if (!field.querySelector('.resize-handle')) {
        const resize = document.createElement('span');
        resize.className = 'resize-handle';
        field.appendChild(resize);
    }

    if (field.dataset.prepared) return;
    field.dataset.prepared = 'true';

    field.addEventListener('pointerdown', event => {
        event.stopPropagation();
        selectField(field, event.shiftKey);
        if (isLocked(field)) {
            event.preventDefault();
            return;
        }
        if (event.target.classList.contains('resize-handle')) {
            event.preventDefault();
            startResize(event, field);
        } else if (event.target.classList.contains('drag-handle') || field.dataset.kind !== 'text') {
            event.preventDefault();
            startDrag(event, field);
        }
    });

    field.addEventListener('contextmenu', event => {
        event.preventDefault();
        if (!selectedFields.has(field)) selectField(field);
        else {
            selected = field;
            syncSelectionClasses();
        }
        showContextMenu(event.clientX, event.clientY);
    });

    const content = getTextContent(field);
    if (content) {
        content.addEventListener('focus', () => {
            selectField(field);
            saveCurrentTextSelection();
        });
        content.addEventListener('input', () => {
            field.dataset.template = cleanFieldHtml(field);
            renderVariableInputs();
        });
        content.addEventListener('keyup', () => {
            field.dataset.template = cleanFieldHtml(field);
            saveCurrentTextSelection();
            updateFormatState();
        });
        content.addEventListener('mouseup', () => {
            saveCurrentTextSelection();
            updateFormatState();
        });
        content.addEventListener('blur', () => {
            field.dataset.template = cleanFieldHtml(field);
            updatePreviewText();
            recordHistory();
        });
    }
}

function ensureTextContent(field) {
    if (field.querySelector('.field-content')) return;
    const content = document.createElement('div');
    content.className = 'field-content';
    content.contentEditable = 'true';
    content.spellcheck = false;
    const nodes = [...field.childNodes].filter(node => {
        return !(node.nodeType === Node.ELEMENT_NODE && (node.classList.contains('drag-handle') || node.classList.contains('resize-handle')));
    });
    nodes.forEach(node => content.appendChild(node));
    field.contentEditable = 'false';
    field.prepend(content);
}

function getTextContent(field) {
    return field?.querySelector?.('.field-content') || null;
}

function selectField(field, additive = false) {
    if (!field) {
        clearSelection();
        return;
    }
    if (!additive) clearSelection(false);
    const fields = field.dataset.group ? groupMembers(field.dataset.group) : [field];
    fields.forEach(item => selectedFields.add(item));
    selected = field;
    syncSelectionClasses();
    selectedPanel.classList.toggle('hidden', !selected);
    if (!selected) return;
    field = selected;
    selectedPanel.classList.toggle('non-text', field.dataset.kind !== 'text');
    fontFamily.value = normalizeFontName(field.style.fontFamily || 'Inter');
    fontSize.value = parseInt(field.style.fontSize || '18', 10);
    lineHeight.value = normalizeLineHeight(field);
    textColor.value = rgbToHex(getComputedStyle(field).color);
    const fill = rgbToHex(getComputedStyle(field).backgroundColor);
    fillColor.value = fill === 'transparent' ? '#ffffff' : fill;
    outlineColor.value = rgbToHex(getComputedStyle(field).borderColor);
    outlineWidth.value = parseInt(getComputedStyle(field).borderWidth || '0', 10);
    outlineEnabled.checked = field.dataset.outline !== 'false' && Number(outlineWidth.value) > 0;
    textAlign.value = field.style.textAlign || 'left';
    verticalAlign.value = field.dataset.verticalAlign || verticalFromJustify(getComputedStyle(field).justifyContent);
    imageVariableRow.classList.toggle('hidden', field.dataset.kind !== 'image-placeholder');
    imageVariableKey.value = field.dataset.variable || '';
    elementRotation.value = Number(field.dataset.rotation || 0);
    elementOpacity.value = Math.round((parseFloat(getComputedStyle(field).opacity || '1')) * 100);
    cornerRadius.value = parseFloat(field.style.borderRadius || '0') || 0;
    toggleGroupLock.textContent = currentGroupLocked() ? 'Unlock Group' : 'Lock Group';
    updateFormatState();
}

function clearSelection(hidePanel = true) {
    selectedFields.clear();
    selected = null;
    document.querySelectorAll('.html-field.selected,.html-field.multi-selected').forEach(item => item.classList.remove('selected', 'multi-selected'));
    hideSelectionBox();
    if (hidePanel) selectedPanel.classList.add('hidden');
}

function syncSelectionClasses() {
    document.querySelectorAll('.html-field.selected,.html-field.multi-selected').forEach(item => item.classList.remove('selected', 'multi-selected'));
    selectedFields.forEach(field => field.classList.add(selectedFields.size > 1 ? 'multi-selected' : 'selected'));
    if (selected) selected.classList.add('selected');
    updateSelectionBox();
}

function selectedItems() {
    return [...selectedFields].filter(item => item.isConnected);
}

function groupMembers(groupId) {
    if (!groupId) return [];
    return [...document.querySelectorAll(`.html-field[data-group="${CSS.escape(groupId)}"]`)];
}

function selectFields(fields) {
    clearSelection(false);
    fields.filter(Boolean).forEach(field => {
        selectedFields.add(field);
        selected = field;
    });
    syncSelectionClasses();
    selectedPanel.classList.toggle('hidden', !selected);
    if (selected) selectField(selected, true);
}

function ensureSelectionBox() {
    if (selectionBox) return;
    selectionBox = document.createElement('div');
    selectionBox.className = 'selection-box';
    selectionBox.addEventListener('pointerdown', event => {
        if (event.button !== 0) return;
        event.preventDefault();
        event.stopPropagation();
        startDrag(event, selectedItems()[0], selectedItems());
    });
    selectionBox.addEventListener('contextmenu', event => {
        event.preventDefault();
        event.stopPropagation();
        showContextMenu(event.clientX, event.clientY);
    });
    certificate.appendChild(selectionBox);
}

function updateSelectionBox() {
    const items = selectedItems();
    if (items.length < 2) {
        hideSelectionBox();
        return;
    }
    ensureSelectionBox();
    const certRect = certificate.getBoundingClientRect();
    const scale = canvasRenderScale();
    const rects = items.map(item => item.getBoundingClientRect());
    const left = (Math.min(...rects.map(rect => rect.left)) - certRect.left) / scale;
    const top = (Math.min(...rects.map(rect => rect.top)) - certRect.top) / scale;
    const right = (Math.max(...rects.map(rect => rect.right)) - certRect.left) / scale;
    const bottom = (Math.max(...rects.map(rect => rect.bottom)) - certRect.top) / scale;
    Object.assign(selectionBox.style, {
        display: 'block',
        left: `${left}px`,
        top: `${top}px`,
        width: `${right - left}px`,
        height: `${bottom - top}px`
    });
}

function hideSelectionBox() {
    if (selectionBox) selectionBox.style.display = 'none';
}

function saveCurrentTextSelection() {
    if (!selected || selected.dataset.kind !== 'text') return;
    const content = getTextContent(selected);
    const selection = window.getSelection();
    if (!content || !selection || selection.rangeCount === 0 || selection.isCollapsed) return;
    const range = selection.getRangeAt(0);
    if (!content.contains(range.commonAncestorContainer)) return;
    savedTextRange = range.cloneRange();
}

function restoreTextSelection() {
    const content = getTextContent(selected);
    if (!content) return;
    content.focus();
    if (!savedTextRange || !content.contains(savedTextRange.commonAncestorContainer)) return;
    const selection = window.getSelection();
    selection.removeAllRanges();
    selection.addRange(savedTextRange);
}

function updateFormatState() {
    const hasText = selected?.dataset.kind === 'text';
    document.querySelectorAll('[data-command], [data-transform], #applyHighlight').forEach(button => button.classList.remove('active'));
    if (!hasText) return;
    try {
        document.querySelector('[data-command="bold"]')?.classList.toggle('active', document.queryCommandState('bold'));
        document.querySelector('[data-command="italic"]')?.classList.toggle('active', document.queryCommandState('italic'));
        document.querySelector('[data-command="underline"]')?.classList.toggle('active', document.queryCommandState('underline'));
    } catch (error) {
        // Some browsers throw when no editable selection exists.
    }
    const transform = activeTransformAtSelection();
    if (transform) document.querySelector(`[data-transform="${transform}"]`)?.classList.add('active');
}

function activeTransformAtSelection() {
    const selection = window.getSelection();
    if (!selection || selection.rangeCount === 0 || !selected) return '';
    let node = selection.anchorNode;
    const content = getTextContent(selected);
    while (node && node !== content) {
        if (node.nodeType === Node.ELEMENT_NODE && node.dataset?.transform) return node.dataset.transform;
        node = node.parentNode;
    }
    return '';
}

function startDrag(event, field, forcedItems = null) {
    beginHistoryMutation();
    const certRect = certificate.getBoundingClientRect();
    const startX = event.clientX;
    const startY = event.clientY;
    const moving = forcedItems || moveSetFor(field);
    const originals = moving.map(item => {
        const rect = item.getBoundingClientRect();
        return {
            item,
            left: rect.left - certRect.left,
            top: rect.top - certRect.top,
            width: rect.width,
            height: rect.height
        };
    });
    const primary = originals.find(item => item.item === field) || originals[0];

    const move = moveEvent => {
        let deltaX = moveEvent.clientX - startX;
        let deltaY = moveEvent.clientY - startY;
        const snapped = snapDelta(primary, deltaX, deltaY, originals, certRect);
        deltaX = snapped.deltaX;
        deltaY = snapped.deltaY;
        originals.forEach(({ item, left, top }) => {
            item.style.left = `${((left + deltaX) / certRect.width) * 100}%`;
            item.style.top = `${((top + deltaY) / certRect.height) * 100}%`;
        });
        updateSelectionBox();
    };
    const up = () => {
        hideGuides();
        updateSelectionBox();
        finishHistoryMutation();
        window.removeEventListener('pointermove', move);
        window.removeEventListener('pointerup', up);
    };
    window.addEventListener('pointermove', move);
    window.addEventListener('pointerup', up);
}

function startResize(event, field) {
    beginHistoryMutation();
    const certRect = certificate.getBoundingClientRect();
    const startX = event.clientX;
    const startY = event.clientY;
    const original = field.getBoundingClientRect();
    const originalLeft = original.left - certRect.left;
    const originalTop = original.top - certRect.top;
    const targets = resizeSnapTargets(field, certRect);

    const move = moveEvent => {
        const desiredRight = originalLeft + original.width + moveEvent.clientX - startX;
        const desiredBottom = originalTop + original.height + moveEvent.clientY - startY;
        const snappedRight = closestSnapTarget(desiredRight, targets.x, 6);
        const snappedBottom = closestSnapTarget(desiredBottom, targets.y, 6);
        const right = Math.max(originalLeft + 20, Math.min(certRect.width, snappedRight ?? desiredRight));
        const bottom = Math.max(originalTop + 12, Math.min(certRect.height, snappedBottom ?? desiredBottom));
        const width = right - originalLeft;
        const height = bottom - originalTop;
        field.style.width = `${(width / certRect.width) * 100}%`;
        field.style.height = `${(height / certRect.height) * 100}%`;
        showGuides(snappedRight, snappedBottom);
        updateSelectionBox();
    };
    const up = () => {
        hideGuides();
        updateSelectionBox();
        finishHistoryMutation();
        window.removeEventListener('pointermove', move);
        window.removeEventListener('pointerup', up);
    };
    window.addEventListener('pointermove', move);
    window.addEventListener('pointerup', up);
}

function resizeSnapTargets(activeField, certRect) {
    const x = [0, certRect.width / 2, certRect.width];
    const y = [0, certRect.height / 2, certRect.height];
    document.querySelectorAll('.html-field').forEach(field => {
        if (field === activeField) return;
        const rect = field.getBoundingClientRect();
        const left = rect.left - certRect.left;
        const top = rect.top - certRect.top;
        x.push(left, left + rect.width / 2, left + rect.width);
        y.push(top, top + rect.height / 2, top + rect.height);
    });
    return { x, y };
}

function closestSnapTarget(value, targets, tolerance) {
    let closest = null;
    targets.forEach(target => {
        if (Math.abs(target - value) > tolerance) return;
        if (closest === null || Math.abs(target - value) < Math.abs(closest - value)) closest = target;
    });
    return closest;
}

function startMarqueeSelection(event) {
    const certRect = certificate.getBoundingClientRect();
    const startX = event.clientX;
    const startY = event.clientY;
    ensureMarquee();
    marquee.style.display = 'block';
    updateMarqueeBox(startX, startY, startX, startY, certRect);
    clearSelection(false);

    const move = moveEvent => {
        updateMarqueeBox(startX, startY, moveEvent.clientX, moveEvent.clientY, certRect);
        const box = marquee.getBoundingClientRect();
        const hits = [...document.querySelectorAll('.html-field')].filter(field => rectsIntersect(box, field.getBoundingClientRect()));
        selectedFields.clear();
        selected = null;
        hits.forEach(field => {
            selectedFields.add(field);
            selected = field;
        });
        syncSelectionClasses();
    };
    const up = () => {
        marquee.style.display = 'none';
        window.removeEventListener('pointermove', move);
        window.removeEventListener('pointerup', up);
        selectedPanel.classList.toggle('hidden', !selected);
        if (selected) {
            syncSelectionClasses();
            updateSelectionBox();
        }
    };
    window.addEventListener('pointermove', move);
    window.addEventListener('pointerup', up);
}

function ensureMarquee() {
    if (marquee) return;
    marquee = document.createElement('div');
    marquee.className = 'marquee-select';
    certificate.appendChild(marquee);
}

function updateMarqueeBox(startX, startY, currentX, currentY, certRect) {
    const scale = canvasRenderScale();
    const left = Math.max(0, Math.min(startX, currentX) - certRect.left) / scale;
    const top = Math.max(0, Math.min(startY, currentY) - certRect.top) / scale;
    const right = Math.min(certRect.width, Math.max(startX, currentX) - certRect.left) / scale;
    const bottom = Math.min(certRect.height, Math.max(startY, currentY) - certRect.top) / scale;
    Object.assign(marquee.style, {
        left: `${left}px`,
        top: `${top}px`,
        width: `${Math.max(0, right - left)}px`,
        height: `${Math.max(0, bottom - top)}px`
    });
}

function rectsIntersect(a, b) {
    return a.left <= b.right && a.right >= b.left && a.top <= b.bottom && a.bottom >= b.top;
}

function moveSetFor(field) {
    if (field.dataset.group) {
        return [...document.querySelectorAll(`.html-field[data-group="${CSS.escape(field.dataset.group)}"]`)].filter(item => !isLocked(item));
    }
    const items = selectedItems();
    return items.length > 1 ? items.filter(item => !isLocked(item)) : [field];
}

function snapDelta(primary, deltaX, deltaY, originals, certRect) {
    const tolerance = 6;
    const targetsX = [0, certRect.width / 2, certRect.width];
    const targetsY = [0, certRect.height / 2, certRect.height];
    document.querySelectorAll('.html-field').forEach(field => {
        if (originals.some(original => original.item === field)) return;
        const rect = field.getBoundingClientRect();
        const left = rect.left - certRect.left;
        const top = rect.top - certRect.top;
        targetsX.push(left, left + rect.width / 2, left + rect.width);
        targetsY.push(top, top + rect.height / 2, top + rect.height);
    });

    const edgesX = [
        primary.left + deltaX,
        primary.left + deltaX + primary.width / 2,
        primary.left + deltaX + primary.width
    ];
    const edgesY = [
        primary.top + deltaY,
        primary.top + deltaY + primary.height / 2,
        primary.top + deltaY + primary.height
    ];
    let bestX = null;
    let bestY = null;
    edgesX.forEach(edge => {
        targetsX.forEach(target => {
            const diff = target - edge;
            if (Math.abs(diff) <= tolerance && (!bestX || Math.abs(diff) < Math.abs(bestX.diff))) bestX = { diff, target };
        });
    });
    edgesY.forEach(edge => {
        targetsY.forEach(target => {
            const diff = target - edge;
            if (Math.abs(diff) <= tolerance && (!bestY || Math.abs(diff) < Math.abs(bestY.diff))) bestY = { diff, target };
        });
    });
    if (bestX) deltaX += bestX.diff;
    if (bestY) deltaY += bestY.diff;
    showGuides(bestX?.target, bestY?.target);
    return { deltaX, deltaY };
}

function showGuides(x, y) {
    ensureGuides();
    const scale = canvasRenderScale();
    verticalGuide.style.display = x == null ? 'none' : 'block';
    horizontalGuide.style.display = y == null ? 'none' : 'block';
    if (x != null) verticalGuide.style.left = `${x / scale}px`;
    if (y != null) horizontalGuide.style.top = `${y / scale}px`;
}

function canvasRenderScale() {
    return certificate.getBoundingClientRect().width / canvasSize.width || 1;
}

function hideGuides() {
    if (verticalGuide) verticalGuide.style.display = 'none';
    if (horizontalGuide) horizontalGuide.style.display = 'none';
}

function ensureGuides() {
    if (!verticalGuide) {
        verticalGuide = document.createElement('div');
        verticalGuide.className = 'snap-guide vertical';
        certificate.appendChild(verticalGuide);
    }
    if (!horizontalGuide) {
        horizontalGuide = document.createElement('div');
        horizontalGuide.className = 'snap-guide horizontal';
        certificate.appendChild(horizontalGuide);
    }
}

function updatePreviewText() {
    document.querySelectorAll('.html-field[data-kind="text"]').forEach(field => {
        ensureTextContent(field);
        if (!field.dataset.template) field.dataset.template = cleanFieldHtml(field);
        getTextContent(field).innerHTML = replaceVariables(field.dataset.template, variableValues);
        prepareField(field);
    });
    document.querySelectorAll('.html-field[data-kind="image-placeholder"]').forEach(field => {
        const key = field.dataset.variable;
        const rawValue = String(variableValues[key] || '').trim();
        const value = normalizeImageSource(rawValue);
        if (!key) return;
        if (!value) {
            renderImagePlaceholderLabel(field);
            return;
        }
        if (isSummarizedImageValue(value)) {
            renderImagePlaceholderLabel(field, 'Paste the full image data');
            return;
        }
        if (!/^data:image\//i.test(value)) {
            renderImagePlaceholderLabel(field, 'Loading image...');
            scheduleImageResolve(key);
            return;
        }
        const img = document.createElement('img');
        img.src = value;
        img.alt = key;
        img.onerror = () => {
            renderImagePlaceholderLabel(field, 'Image failed to load');
        };
        field.innerHTML = '';
        field.appendChild(img);
        prepareField(field);
    });
}

function renderVariableInputs() {
    const names = extractVariableNames();
    const imageNames = extractImageVariableNames();
    variablePanel.innerHTML = '';
    names.forEach(name => {
        if (!(name in variableValues)) variableValues[name] = '';
        const label = document.createElement('label');
        label.textContent = toTitle(name);
        if (imageNames.has(name)) {
            label.appendChild(renderImageVariableInput(name));
        } else {
            const input = document.createElement('input');
            input.dataset.var = name;
            input.value = variableValues[name];
            input.addEventListener('input', () => {
                variableValues[name] = input.value;
                updatePreviewText();
            });
            label.appendChild(input);
        }
        variablePanel.appendChild(label);
    });
}

function renderImageVariableInput(name) {
    const wrapper = document.createElement('div');
    wrapper.className = 'image-var-input';
    const text = document.createElement('textarea');
    text.dataset.var = name;
    text.placeholder = 'Paste URL, raw base64, or data:image/...;base64,...';
    text.value = variableValues[name] || '';
    text.addEventListener('input', () => {
        variableValues[name] = text.value.trim();
        updatePreviewText();
        scheduleImageResolve(name);
    });

    const file = document.createElement('input');
    file.type = 'file';
    file.accept = 'image/*';
    file.addEventListener('change', async () => {
        const selectedFile = file.files[0];
        if (!selectedFile) return;
        variableValues[name] = await fileToDataUrl(selectedFile);
        text.value = variableValues[name];
        updatePreviewText();
    });

    wrapper.appendChild(text);
    wrapper.appendChild(file);
    return wrapper;
}

function renderImagePlaceholderLabel(field, text = '') {
    field.innerHTML = `<span>{{${escapeHtml(field.dataset.variable || 'image')}}}${text ? `<br>${escapeHtml(text)}` : ''}</span>`;
    prepareField(field);
}

function scheduleImageResolve(name) {
    const source = String(variableValues[name] || '').trim();
    if (!source || isSummarizedImageValue(source) || /^data:image\//i.test(normalizeImageSource(source))) return;
    clearTimeout(imageResolveTimers.get(name));
    imageResolveTimers.set(name, setTimeout(() => resolveImageVariable(name), 450));
}

async function resolveImageVariable(name) {
    const source = String(variableValues[name] || '').trim();
    if (!source || isSummarizedImageValue(source) || /^data:image\//i.test(normalizeImageSource(source))) return;
    try {
        const response = await fetch('/api/html-certificates/resolve-image', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ source })
        });
        if (!response.ok) throw new Error(await response.text());
        const data = await response.json();
        if (!data.dataUrl) return;
        variableValues[name] = data.dataUrl;
        const input = [...variablePanel.querySelectorAll('[data-var]')].find(item => item.dataset.var === name);
        if (input) input.value = data.dataUrl;
        updatePreviewText();
    } catch (error) {
        [...document.querySelectorAll('.html-field[data-kind="image-placeholder"]')]
            .filter(field => field.dataset.variable === name)
            .forEach(field => renderImagePlaceholderLabel(field, 'Image failed to load'));
        console.warn(`Image variable ${name} could not be resolved`, error);
    }
}

function extractVariableNames() {
    const names = new Set();
    document.querySelectorAll('.html-field[data-kind="text"]').forEach(field => {
        const template = field.dataset.template || cleanFieldHtml(field);
        for (const match of template.matchAll(/\{\{\s*([a-zA-Z0-9_.-]+)\s*\}\}/g)) {
            names.add(match[1]);
        }
    });
    document.querySelectorAll('.html-field[data-kind="image-placeholder"]').forEach(field => {
        if (field.dataset.variable) names.add(field.dataset.variable);
    });
    return [...names].sort();
}

function extractImageVariableNames() {
    const names = new Set();
    document.querySelectorAll('.html-field[data-kind="image-placeholder"]').forEach(field => {
        if (field.dataset.variable) names.add(field.dataset.variable);
    });
    return names;
}

function replaceVariables(template, values) {
    const wrapper = document.createElement('div');
    wrapper.innerHTML = template.replace(/\{\{\s*([a-zA-Z0-9_.-]+)\s*\}\}/g, (_, key) => escapeHtml(values[key] || `{{${key}}}`));
    applyRenderedTransforms(wrapper);
    return wrapper.innerHTML;
}

function applyCaseTransform(transform) {
    const content = getTextContent(selected);
    if (!content) return;
    restoreTextSelection();
    const selection = window.getSelection();
    if (!selection || selection.rangeCount === 0 || selection.isCollapsed || !content.contains(selection.anchorNode)) return;
    if (transform === 'clear') {
        clearCaseTransform(selection.getRangeAt(0), content);
    } else {
        const span = document.createElement('span');
        span.dataset.transform = transform;
        try {
            selection.getRangeAt(0).surroundContents(span);
        } catch (e) {
            const range = selection.getRangeAt(0);
            span.appendChild(range.extractContents());
            range.insertNode(span);
        }
    }
    selected.dataset.template = cleanFieldHtml(selected);
    updatePreviewText();
}

function clearCaseTransform(range, content) {
    const spans = [...content.querySelectorAll('[data-transform]')].filter(span => range.intersectsNode(span));
    spans.forEach(span => {
        span.replaceWith(...span.childNodes);
    });
}

function applyRenderedTransforms(root) {
    root.querySelectorAll('[data-transform]').forEach(span => {
        const transform = span.dataset.transform;
        span.textContent = transformText(span.textContent, transform);
    });
}

function transformText(value, transform) {
    if (transform === 'upper') return value.toUpperCase();
    if (transform === 'lower') return value.toLowerCase();
    if (transform === 'title') return value.toLowerCase().replace(/\\b[\\p{L}\\p{N}]/gu, char => char.toUpperCase());
    if (transform === 'sentence') return value.toLowerCase().replace(/(^\\s*[\\p{L}\\p{N}]|[.!?]\\s+[\\p{L}\\p{N}])/gu, char => char.toUpperCase());
    return value;
}

function cleanFieldHtml(source) {
    const wrapper = document.createElement('div');
    if (source instanceof Element) {
        const content = getTextContent(source);
        wrapper.innerHTML = content ? content.innerHTML : source.innerHTML;
    } else {
        wrapper.innerHTML = source || '';
    }
    wrapper.querySelectorAll('.drag-handle,.resize-handle').forEach(node => node.remove());
    return wrapper.innerHTML;
}

async function exportImage(type) {
    const button = type === 'png' ? exportPng : exportPdf;
    try {
        await runWithBusy({
            button,
            buttonText: type === 'png' ? 'Exporting PNG' : 'Exporting PDF',
            message: type === 'png' ? 'Rendering PNG...' : 'Rendering PDF...'
        }, async () => {
            selectField(null);
            document.body.classList.add('exporting');
            await new Promise(resolve => requestAnimationFrame(resolve));
            try {
                const canvas = await renderCertificateCanvas();

                if (type === 'png') {
                    downloadUrl(canvas.toDataURL('image/png'), 'certificate-html.png');
                    return;
                }

                const { jsPDF } = window.jspdf;
                const pdf = new jsPDF({ orientation: 'landscape', unit: 'pt', format: 'a4' });
                const image = canvas.toDataURL('image/png');
                const bleed = 1.5;
                pdf.addImage(image, 'PNG', -bleed, -bleed, pdf.internal.pageSize.getWidth() + bleed * 2, pdf.internal.pageSize.getHeight() + bleed * 2);
                pdf.save('certificate-html.pdf');
            } finally {
                document.body.classList.remove('exporting');
            }
        });
    } catch (error) {
        alert(`Could not export ${type.toUpperCase()}: ${error.message}`);
    }
}

async function generateFromApi() {
    try {
        await runWithBusy({
            button: generateApiPdf,
            buttonText: 'Generating PDF',
            message: 'Generating API PDF...'
        }, async () => {
            selectField(null);
            await materializeImagePlaceholders();
            document.body.classList.add('exporting');
            await new Promise(resolve => requestAnimationFrame(resolve));
            let imageDataUrl;
            try {
                const canvas = await renderCertificateCanvas();
                imageDataUrl = canvas.toDataURL('image/png');
            } finally {
                document.body.classList.remove('exporting');
            }

            const response = await fetch('/api/html-certificates/rendered-pdf', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ name: 'certificate-api-generated', imageDataUrl })
            });
            if (!response.ok) {
                alert(await response.text());
                return;
            }
            const blob = await response.blob();
            downloadUrl(URL.createObjectURL(blob), 'certificate-api-generated.pdf');
        });
    } catch (error) {
        alert(`Could not generate PDF: ${error.message}`);
    }
}

async function renderCertificateCanvas() {
    const transform = certificate.style.transform;
    certificate.style.transform = 'none';
    await new Promise(resolve => requestAnimationFrame(resolve));
    try {
        const renderScale = Math.min(2, 4000 / Math.max(canvasSize.width, canvasSize.height));
        return await html2canvas(certificate, {
            scale: Math.max(1, renderScale),
            width: canvasSize.width,
            height: canvasSize.height,
            backgroundColor: '#ffffff',
            useCORS: true
        });
    } finally {
        certificate.style.transform = transform;
    }
}

async function materializeImagePlaceholders() {
    const placeholders = [...document.querySelectorAll('.html-field[data-kind="image-placeholder"]')];
    for (const field of placeholders) {
        const key = field.dataset.variable;
        const source = variableValues[key];
        if (!key || !source) continue;
        const img = field.querySelector('img');
        if (!img) continue;
        try {
            const response = await fetch('/api/html-certificates/resolve-image', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ source })
            });
            if (!response.ok) throw new Error(await response.text());
            const data = await response.json();
            if (data.dataUrl) {
                variableValues[key] = data.dataUrl;
                img.src = data.dataUrl;
            }
        } catch (error) {
            console.warn(`Could not resolve image placeholder ${key}`, error);
        }
    }
    await Promise.all(placeholders.map(field => {
        const img = field.querySelector('img');
        if (!img || img.complete) return Promise.resolve();
        return new Promise(resolve => {
            img.onload = resolve;
            img.onerror = resolve;
        });
    }));
}

function serializeTemplate(options = {}) {
    const images = {};
    const imageVariables = extractImageVariableNames();
    const variables = buildVariableDefinitions(imageVariables);
    const values = buildExportValues(imageVariables, options.rawValues === true);
    const items = [...document.querySelectorAll('.html-field')].map((field, index) => fieldToItem(field, index, images));
    return {
        version: 1,
        name: documentName.value.trim() || 'Untitled document',
        size: {
            width: canvasSize.width,
            height: canvasSize.height,
            unit: 'px'
        },
        variables,
        values,
        pages: [
            {
                name: 'Page 1',
                background: 'page_1_background',
                backgroundColor: rgbToHex(getComputedStyle(certificate).backgroundColor),
                items
            }
        ],
        assets: {
            backgrounds: {
                page_1_background: backgroundDataUrl
            },
            images
        }
    };
}

function fieldToItem(field, index, images = {}) {
    if (field.dataset.kind === 'text') field.dataset.template = field.dataset.template || cleanFieldHtml(field);
    const rect = field.getBoundingClientRect();
    const parent = certificate.getBoundingClientRect();
    const styleX = parseFloat(field.style.left);
    const styleY = parseFloat(field.style.top);
    const styleWidth = parseFloat(field.style.width);
    const styleHeight = parseFloat(field.style.height);
    const image = field.querySelector('img');
    const imageAssetId = image?.src ? `image_${index + 1}` : '';
    if (imageAssetId) images[imageAssetId] = image.src;
    const kind = field.dataset.kind;
    const computed = getComputedStyle(field);
    const item = {
        id: `item_${index + 1}`,
        type: kind === 'rect' ? 'rectangle' : kind,
        box: {
            x: round(Number.isFinite(styleX) ? styleX / 100 : (rect.left - parent.left) / parent.width),
            y: round(Number.isFinite(styleY) ? styleY / 100 : (rect.top - parent.top) / parent.height),
            w: round(Number.isFinite(styleWidth) ? styleWidth / 100 : rect.width / parent.width),
            h: round(Number.isFinite(styleHeight) ? styleHeight / 100 : rect.height / parent.height)
        },
        zIndex: index
    };
    if (field.dataset.group) item.group = field.dataset.group;
    if (field.dataset.locked === 'true') item.locked = true;
    if (kind === 'text') item.text = field.dataset.template || cleanFieldHtml(field);
    if (kind === 'image') item.image = imageAssetId;
    if (kind === 'image-placeholder') {
        item.variable = field.dataset.variable || '';
        item.fit = 'contain';
    }
    item.style = {
        font: normalizeFontName(field.style.fontFamily || computed.fontFamily || 'Inter'),
        size: parseFloat(field.style.fontSize || computed.fontSize || '18'),
        line: normalizeLineHeight(field),
        color: rgbToHex(computed.color),
        fill: rgbToHex(computed.backgroundColor),
        align: field.style.textAlign || computed.textAlign || 'left',
        valign: field.dataset.verticalAlign || verticalFromJustify(computed.justifyContent),
        rotation: Number(field.dataset.rotation || 0),
        opacity: parseFloat(computed.opacity || '1'),
        radius: parseFloat(field.style.borderRadius || '0') || 0,
        outline: field.dataset.outline !== 'false' && parseFloat(computed.borderWidth || '0') > 0,
        outlineColor: rgbToHex(computed.borderColor),
        outlineWidth: field.dataset.outline === 'false' ? 0 : parseFloat(computed.borderWidth || '0')
    };
    return item;
}

function buildVariableDefinitions(imageVariables) {
    const variables = {};
    extractVariableNames().forEach(name => {
        const isImage = imageVariables.has(name);
        variables[name] = {
            type: isImage ? 'image' : 'text',
            label: labelFromKey(name),
            required: false
        };
        const sample = summarizeExportValue(getVariableExportValue(name, isImage), isImage);
        if (sample) variables[name].sample = sample;
    });
    return variables;
}

function buildExportValues(imageVariables, rawValues = false) {
    const values = {};
    extractVariableNames().forEach(name => {
        const isImage = imageVariables.has(name);
        const value = getVariableExportValue(name, isImage);
        values[name] = rawValues ? value : summarizeExportValue(value, isImage);
    });
    return values;
}

function getVariableExportValue(name, isImage) {
    let value = String(variableValues[name] || '').trim();
    if (!isImage) return value;
    if (!isSummarizedImageValue(value)) return value;

    const placeholder = [...document.querySelectorAll('.html-field[data-kind="image-placeholder"]')]
        .find(field => field.dataset.variable === name);
    const renderedImage = placeholder?.querySelector('img')?.src || '';
    if (renderedImage && !isSummarizedImageValue(renderedImage)) return renderedImage;
    return value;
}

function summarizeExportValue(value, isImage) {
    const text = String(value || '').trim();
    if (!isImage || !text) return text;
    if (text.startsWith('http://') || text.startsWith('https://')) return text;
    if (text.startsWith('data:image/')) {
        const mime = text.slice(5, text.indexOf(';')) || 'image/png';
        return `data:${mime};base64,...`;
    }
    if (text.length > 120) return 'raw-base64';
    return text;
}

function isSummarizedImageValue(value) {
    const text = String(value || '').trim();
    return /^data:image\/[^;]+;base64,\.\.\.$/i.test(text) || text === 'raw-base64';
}

function restoreImageValuesFromLegacyTemplate(template) {
    const variables = template.variables || {};
    Object.entries(variables).forEach(([name, definition]) => {
        if (!definition || definition.type !== 'image') return;
        const current = String(variableValues[name] || '').trim();
        const sample = String(definition.sample || '').trim();
        if ((!current || isSummarizedImageValue(current)) && sample && !isSummarizedImageValue(sample)) {
            variableValues[name] = sample;
        }
    });
}

function labelFromKey(name) {
    return String(name || '')
        .replace(/[_.-]+/g, ' ')
        .replace(/\s+/g, ' ')
        .trim()
        .replace(/\b\w/g, char => char.toUpperCase());
}

function markDocumentDirty() {
    if (loadingTemplate || restoringHistory || suppressDocumentDirty) return;
    documentDirty = true;
    saveStatus.textContent = currentTemplateId ? 'Unsaved changes' : 'Not saved';
    if (currentTemplateId) {
        clearTimeout(serverSaveTimer);
        serverSaveTimer = setTimeout(() => saveCurrentTemplate({ silent: true }), 1600);
    }
}

async function runWithBusy(options = {}, task) {
    if (options.button?.dataset.busy === 'true') return undefined;
    const restoreButton = options.button ? setButtonBusy(options.button, true, options.buttonText) : null;
    const previousStatus = saveStatus.textContent;
    if (options.status) saveStatus.textContent = options.status;
    if (options.message) showBusyOverlay(options.message);
    await new Promise(resolve => requestAnimationFrame(resolve));
    try {
        return await task();
    } finally {
        if (restoreButton) restoreButton();
        if (options.message) hideBusyOverlay();
        if (options.restoreStatus && options.status && saveStatus.textContent === options.status) {
            saveStatus.textContent = previousStatus;
        }
    }
}

function setButtonBusy(button, busy, label = 'Working') {
    if (!button || button.dataset.busy === 'true') return null;
    const originalHtml = button.innerHTML;
    const originalDisabled = button.disabled;
    button.dataset.busy = busy ? 'true' : 'false';
    button.disabled = true;
    button.classList.add('is-busy');
    button.innerHTML = `<span class="spinner" aria-hidden="true"></span><span>${escapeHtml(label)}</span>`;
    return () => {
        button.innerHTML = originalHtml;
        button.disabled = originalDisabled;
        button.classList.remove('is-busy');
        delete button.dataset.busy;
        window.lucide?.createIcons();
    };
}

function showBusyOverlay(message) {
    if (!busyOverlay) return;
    if (busyMessage) busyMessage.textContent = message || 'Working...';
    busyOverlay.classList.remove('hidden');
}

function hideBusyOverlay() {
    busyOverlay?.classList.add('hidden');
}

async function saveCurrentTemplate(options = {}) {
    const name = documentName.value.trim();
    if (!name) {
        if (!options.silent) alert('Enter a document name before saving.');
        return;
    }
    clearTimeout(serverSaveTimer);
    await runWithBusy({
        button: options.silent ? null : saveTemplate,
        buttonText: 'Saving',
        status: 'Saving...'
    }, async () => {
        try {
            const response = await fetch(currentTemplateId ? `/api/html-templates/${currentTemplateId}` : '/api/html-templates', {
                method: currentTemplateId ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({
                    name,
                    template: serializeTemplate({ rawValues: true })
                })
            });
            if (!response.ok) throw new Error(await apiErrorMessage(response));
            const saved = await response.json();
            currentTemplateId = saved.id;
            documentDirty = false;
            saveStatus.textContent = 'Saved';
            await refreshSavedTemplates();
        } catch (error) {
            saveStatus.textContent = 'Save failed';
            if (!options.silent) alert(`Could not save template: ${error.message}`);
        }
    });
}

async function refreshSavedTemplates() {
    try {
        const response = await fetch('/api/html-templates');
        if (!response.ok) throw new Error(await apiErrorMessage(response));
        const templates = await response.json();
        savedTemplateList.innerHTML = '<option value="">Unsaved document</option>';
        templates.forEach(template => {
            const option = document.createElement('option');
            option.value = template.id;
            option.textContent = template.name;
            savedTemplateList.appendChild(option);
        });
        savedTemplateList.value = currentTemplateId || '';
    } catch (error) {
        console.warn('Could not load saved HTML templates', error);
    }
}

async function loadSelectedTemplate() {
    const id = savedTemplateList.value;
    if (!id) return;
    if (documentDirty && !confirm('Discard unsaved changes and load this template?')) return;
    await runWithBusy({ button: loadTemplateButton, buttonText: 'Loading', status: 'Loading template...' }, async () => {
        try {
            const response = await fetch(`/api/html-templates/${id}`);
            if (!response.ok) throw new Error(await apiErrorMessage(response));
            const saved = await response.json();
            currentTemplateId = saved.id;
            suppressDocumentDirty = true;
            loadTemplate(saved.template);
            documentName.value = saved.name;
            documentDirty = false;
            saveStatus.textContent = 'Saved';
            resetHistory();
            savedTemplateList.value = saved.id;
            setTimeout(() => {
                suppressDocumentDirty = false;
            }, 0);
        } catch (error) {
            suppressDocumentDirty = false;
            alert(`Could not load template: ${error.message}`);
        }
    });
}

function createNewTemplate() {
    if (documentDirty && !confirm('Discard unsaved changes and create a new template?')) return;
    currentTemplateId = null;
    loadTemplate({
        version: 1,
        name: 'Untitled document',
        size: { width: 1123, height: 794, unit: 'px' },
        values: {},
        pages: [{ name: 'Page 1', backgroundColor: '#ffffff', items: [] }],
        assets: { backgrounds: {}, images: {} }
    });
    documentName.value = 'Untitled document';
    documentDirty = false;
    saveStatus.textContent = 'Not saved';
    savedTemplateList.value = '';
    resetHistory();
}

async function deleteSelectedTemplate() {
    const id = savedTemplateList.value;
    if (!id) return;
    const label = savedTemplateList.options[savedTemplateList.selectedIndex]?.textContent || 'this template';
    if (!confirm(`Delete "${label}" from saved templates?`)) return;
    await runWithBusy({ button: deleteTemplateButton, buttonText: 'Deleting', status: 'Deleting template...' }, async () => {
        try {
            const response = await fetch(`/api/html-templates/${id}`, { method: 'DELETE' });
            if (!response.ok) throw new Error(await apiErrorMessage(response));
            if (currentTemplateId === id) {
                currentTemplateId = null;
                documentDirty = true;
                saveStatus.textContent = 'Not saved';
            }
            await refreshSavedTemplates();
        } catch (error) {
            alert(`Could not delete template: ${error.message}`);
        }
    });
}

async function apiErrorMessage(response) {
    const text = await response.text();
    try {
        const payload = JSON.parse(text);
        return payload.error || payload.message || text;
    } catch (error) {
        return text || `Request failed with status ${response.status}`;
    }
}

async function copyTemplateJson() {
    await runWithBusy({ button: copyJson, buttonText: 'Copying', status: 'Preparing JSON...' }, async () => {
        const json = JSON.stringify(serializeTemplate({ rawValues: true }), null, 2);
        try {
            await navigator.clipboard.writeText(json);
            saveStatus.textContent = 'Template JSON copied';
            setTimeout(() => {
                if (saveStatus.textContent === 'Template JSON copied') {
                    saveStatus.textContent = documentDirty ? 'Unsaved changes' : 'Saved';
                }
            }, 1200);
        } catch (error) {
            downloadUrl(`data:application/json;charset=utf-8,${encodeURIComponent(json)}`, 'certificate-template.json');
        }
    });
}

async function importTemplateFile() {
    const file = importJsonInput.files[0];
    if (!file) return;
    await runWithBusy({ button: importJsonButton, buttonText: 'Importing', status: 'Importing template...' }, async () => {
        try {
            const template = JSON.parse(await file.text());
            loadTemplate(template);
            currentTemplateId = null;
            resetHistory();
            markDocumentDirty();
        } catch (error) {
            alert(`Could not import template JSON: ${error.message}`);
        } finally {
            importJsonInput.value = '';
        }
    });
}

async function pasteTemplateJson() {
    await runWithBusy({ button: pasteJson, buttonText: 'Pasting', status: 'Reading JSON...' }, async () => {
        try {
            const text = await navigator.clipboard.readText();
            loadTemplate(JSON.parse(text));
            currentTemplateId = null;
            resetHistory();
            markDocumentDirty();
        } catch (error) {
            const fallback = prompt('Paste Template JSON');
            if (!fallback) return;
            try {
                loadTemplate(JSON.parse(fallback));
                currentTemplateId = null;
                resetHistory();
                markDocumentDirty();
            } catch (innerError) {
                alert(`Could not import pasted JSON: ${innerError.message}`);
            }
        }
    });
}

function loadTemplate(template, options = {}) {
    if (!template || !Array.isArray(template.pages)) {
        throw new Error('Expected exported template JSON with pages[].items.');
    }
    loadingTemplate = true;
    try {
        clearSelection();
        if (template.name) documentName.value = template.name;
        const templateSize = template.size || {};
        setCanvasSize(templateSize.width || 1123, templateSize.height || 794, {
            scaleContent: false,
            record: false
        });
        certificate.querySelectorAll('.html-field').forEach(field => field.remove());
        const page = template.pages[0] || {};
        const assets = template.assets || {};
        const backgrounds = assets.backgrounds || {};
        const backgroundRef = page.background || page.backgroundRef;
        backgroundDataUrl = page.backgroundDataUrl || backgrounds[backgroundRef] || Object.values(backgrounds)[0] || template.backgroundDataUrl || '';
        certificate.style.backgroundImage = backgroundDataUrl ? `url("${backgroundDataUrl}")` : '';
        certificate.classList.toggle('has-bg', Boolean(backgroundDataUrl));
        certificate.style.backgroundColor = page.backgroundColor || template.backgroundColor || '#ffffff';
        pageBackgroundColor.value = rgbToHex(getComputedStyle(certificate).backgroundColor);

        Object.keys(variableValues).forEach(key => delete variableValues[key]);
        Object.assign(variableValues, template.values || {});
        restoreImageValuesFromLegacyTemplate(template);

        const items = page.items || page.elements || template.elements || [];
        const images = assets.images || {};
        items.forEach((item, index) => {
            const field = fieldFromItem(item, images);
            field.style.zIndex = String(item.zIndex ?? item.z ?? index);
            if (item.group) {
                field.dataset.group = item.group;
                field.classList.add('grouped');
            }
            if (item.locked) {
                field.dataset.locked = 'true';
                field.classList.add('locked');
            }
            certificate.appendChild(field);
            prepareField(field);
        });
        groupSerial = Math.max(groupSerial, nextGroupSerial());
        renderVariableInputs();
        updatePreviewText();
    } finally {
        loadingTemplate = false;
    }
    if (!options.skipDraftSave) saveDraft();
}

function startAutosave() {
    const observer = new MutationObserver(scheduleDraftSave);
    observer.observe(certificate, {
        attributes: true,
        childList: true,
        characterData: true,
        subtree: true,
        attributeFilter: ['style', 'data-template', 'data-variable', 'data-group', 'data-locked', 'data-outline']
    });
    window.addEventListener('beforeunload', saveDraft);
}

function scheduleDraftSave() {
    if (loadingTemplate) return;
    markDocumentDirty();
    clearTimeout(autosaveTimer);
    autosaveTimer = setTimeout(saveDraft, 500);
    scheduleHistorySave();
}

function saveDraft() {
    if (loadingTemplate) return;
    try {
        localStorage.setItem(autosaveKey, JSON.stringify(serializeTemplate({ rawValues: true })));
    } catch (error) {
        console.warn('Could not autosave template draft', error);
    }
}

function scheduleHistorySave() {
    if (loadingTemplate || restoringHistory || suppressHistoryMutations) return;
    clearTimeout(historyTimer);
    historyTimer = setTimeout(() => recordHistory(), 450);
}

function recordHistory(force = false) {
    if (loadingTemplate || restoringHistory) return;
    const snapshot = historySnapshot();
    if (force || committedHistorySnapshot === null) {
        committedHistorySnapshot = snapshot;
        updateUndoRedoButtons();
        return;
    }
    if (committedHistorySnapshot === snapshot) return;
    undoStack.push(committedHistorySnapshot);
    if (undoStack.length > maxHistory) undoStack.shift();
    committedHistorySnapshot = snapshot;
    redoStack.length = 0;
    updateUndoRedoButtons();
}

function historySnapshot() {
    return JSON.stringify(serializeTemplate({ rawValues: true }));
}

function resetHistory() {
    clearTimeout(historyTimer);
    undoStack.length = 0;
    redoStack.length = 0;
    committedHistorySnapshot = null;
    recordHistory(true);
}

function beginHistoryMutation() {
    clearTimeout(historyTimer);
    recordHistory();
}

function finishHistoryMutation() {
    recordHistory();
    markDocumentDirty();
}

function undoChange() {
    clearTimeout(historyTimer);
    recordHistory();
    if (!undoStack.length) return;
    redoStack.push(committedHistorySnapshot);
    committedHistorySnapshot = undoStack.pop();
    applyHistorySnapshot(committedHistorySnapshot);
}

function redoChange() {
    clearTimeout(historyTimer);
    if (!redoStack.length) return;
    undoStack.push(committedHistorySnapshot);
    committedHistorySnapshot = redoStack.pop();
    applyHistorySnapshot(committedHistorySnapshot);
}

function applyHistorySnapshot(snapshot) {
    restoringHistory = true;
    suppressHistoryMutations = true;
    try {
        loadTemplate(JSON.parse(snapshot), { skipDraftSave: true });
        clearSelection();
    } finally {
        restoringHistory = false;
        updateUndoRedoButtons();
        saveDraft();
        setTimeout(() => {
            suppressHistoryMutations = false;
        }, 0);
    }
    markDocumentDirty();
}

function updateUndoRedoButtons() {
    undoAction.disabled = undoStack.length === 0;
    redoAction.disabled = redoStack.length === 0;
}

function restoreDraftIfAvailable() {
    const raw = localStorage.getItem(autosaveKey);
    if (!raw) return;
    try {
        if (confirm('Restore the last saved certificate draft?')) {
            loadTemplate(JSON.parse(raw));
        }
    } catch (error) {
        localStorage.removeItem(autosaveKey);
        console.warn('Could not restore saved draft', error);
    }
}

function fieldFromItem(item, images) {
    const type = item.type || item.kind || 'text';
    const kind = type === 'rectangle' ? 'rect' : type;
    const field = document.createElement('div');
    const shapeClass = kind === 'line'
        ? ' html-line'
        : kind === 'ellipse'
            ? ' html-ellipse'
            : kind === 'triangle'
                ? ' html-triangle'
                : '';
    field.className = `html-field${kind === 'rect' ? ' html-cover' : ''}${kind.startsWith('image') ? ' html-image' : ''}${kind === 'image-placeholder' ? ' html-image-placeholder' : ''}${shapeClass}`;
    field.dataset.kind = kind;
    field.contentEditable = 'false';
    const box = item.box || item;
    Object.assign(field.style, {
        left: percent(box.x),
        top: percent(box.y),
        width: percent(box.w ?? box.width),
        height: percent(box.h ?? box.height)
    });

    if (kind === 'text') {
        field.dataset.template = item.text || item.template || '';
        field.innerHTML = field.dataset.template;
    } else if (kind === 'image') {
        const src = item.imageDataUrl || images[item.image || item.imageRef] || '';
        field.innerHTML = src ? `<img src="${src}" alt="">` : '';
    } else if (kind === 'image-placeholder') {
        field.dataset.variable = item.variable || item.imageVariable || '';
        field.innerHTML = `<span>{{${escapeHtml(field.dataset.variable || 'image')}}}</span>`;
    }
    applyImportedStyle(field, item.style || item);
    return field;
}

function applyImportedStyle(field, style) {
    if (!style) return;
    const font = style.font || style.fontFamily;
    const size = style.size || style.fontSize;
    const line = style.line || style.lineHeight;
    const fill = style.fill || style.backgroundColor;
    const align = style.align || style.textAlign;
    const valign = style.valign || style.verticalAlign;
    const outlineWidthValue = style.outline === false ? 0 : (style.outlineWidth ?? style.borderWidth ?? 0);
    if (font) field.style.fontFamily = font;
    if (size) field.style.fontSize = `${size}px`;
    if (line) field.style.lineHeight = line;
    if (style.color) field.style.color = style.color;
    if (fill) field.style.backgroundColor = fill;
    if (align) field.style.textAlign = align;
    if (style.rotation != null) {
        field.dataset.rotation = String(style.rotation);
        field.style.transform = `rotate(${style.rotation}deg)`;
    }
    if (style.opacity != null) field.style.opacity = String(style.opacity);
    if (style.radius != null) field.style.borderRadius = `${style.radius}px`;
    if (valign) {
        field.dataset.verticalAlign = valign;
        field.style.justifyContent = cssJustify(valign);
    }
    field.dataset.outline = outlineWidthValue > 0 ? 'true' : 'false';
    field.style.borderColor = style.outlineColor || style.borderColor || '#7c3aed';
    field.style.borderWidth = outlineWidthValue > 0 ? `${outlineWidthValue}px` : '0';
    field.style.borderStyle = outlineWidthValue > 0 ? 'solid' : 'none';
}

function percent(value) {
    return `${(Number(value) || 0) * 100}%`;
}

function pointInCertificate(clientX, clientY) {
    const rect = certificate.getBoundingClientRect();
    return {
        x: Math.max(0, Math.min(100, ((clientX - rect.left) / rect.width) * 100)),
        y: Math.max(0, Math.min(100, ((clientY - rect.top) / rect.height) * 100))
    };
}

function createShape(kind) {
    beginHistoryMutation();
    const field = document.createElement('div');
    const className = kind === 'line' ? 'html-line' : kind === 'ellipse' ? 'html-ellipse' : 'html-triangle';
    field.className = `html-field ${className}`;
    field.dataset.kind = kind;
    field.dataset.outline = 'false';
    field.dataset.rotation = '0';
    field.contentEditable = 'false';
    const style = kind === 'line'
        ? { left: '35%', top: '45%', width: '30%', height: '0.6%', backgroundColor: '#111827' }
        : kind === 'ellipse'
            ? { left: '40%', top: '35%', width: '16%', height: '20%', backgroundColor: '#38bdf8', borderRadius: '50%' }
            : { left: '40%', top: '35%', width: '16%', height: '20%', backgroundColor: '#f59e0b' };
    Object.assign(field.style, style, {
        borderWidth: '0',
        borderStyle: 'none'
    });
    certificate.appendChild(field);
    prepareField(field);
    selectField(field);
    finishHistoryMutation();
}

function createToolAt(tool, x, y) {
    if (tool === 'image') {
        addImage.click();
        return;
    }
    if (tool === 'text') {
        addText.click();
    } else if (tool === 'rect') {
        addCover.click();
    } else if (tool === 'line') {
        addLine.click();
    } else if (tool === 'ellipse') {
        addEllipse.click();
    } else if (tool === 'triangle') {
        addTriangle.click();
    } else if (tool === 'image-placeholder') {
        addImagePlaceholder.click();
    }
    if (!selected) return;
    selected.style.left = `${x}%`;
    selected.style.top = `${y}%`;
}

function nudgeSelection(key, pixels) {
    const items = selectedItems().filter(item => !isLocked(item));
    if (!items.length) return;
    const scale = canvasRenderScale();
    const dx = key === 'ArrowLeft' ? -pixels : key === 'ArrowRight' ? pixels : 0;
    const dy = key === 'ArrowUp' ? -pixels : key === 'ArrowDown' ? pixels : 0;
    items.forEach(item => {
        const left = parseFloat(item.style.left || '0') + ((dx / scale) / canvasSize.width) * 100;
        const top = parseFloat(item.style.top || '0') + ((dy / scale) / canvasSize.height) * 100;
        item.style.left = `${left}%`;
        item.style.top = `${top}%`;
    });
    updateSelectionBox();
    recordHistory();
}

function nextGroupSerial() {
    const numbers = [...document.querySelectorAll('.html-field[data-group]')]
        .map(field => Number(String(field.dataset.group).replace(/\D+/g, '')))
        .filter(Number.isFinite);
    return numbers.length ? Math.max(...numbers) + 1 : 1;
}

function duplicateSelected(targets = null) {
    const items = connectedFields(targets || selectedItems());
    if (!items.length) return;
    try {
        beginHistoryMutation();
        const copyData = captureFields(items);
        const copies = fieldsFromCopyData(copyData, 2);
        appendAndSelectCopies(copies);
        finishHistoryMutation();
    } catch (error) {
        alert(error.message);
    }
}

function deleteCurrent(targets = null) {
    const items = connectedFields(targets || selectedItems());
    if (!items.length) return;
    if (items.some(isLocked)) {
        alert('This selection contains a locked group. Unlock it before deleting.');
        return;
    }
    beginHistoryMutation();
    items.forEach(item => item.remove());
    clearSelection();
    hideSelectionBox();
    renderVariableInputs();
    finishHistoryMutation();
}

function showContextMenu(x, y) {
    contextPastePoint = pointInCertificate(x, y);
    contextActionFields = selectedItems();
    updateContextMenuOptions();
    contextMenu.style.left = `${x}px`;
    contextMenu.style.top = `${y}px`;
    contextMenu.classList.remove('hidden');
}

function hideContextMenu() {
    contextMenu.classList.add('hidden');
}

function updateContextMenuOptions() {
    const hasSelection = selectedItems().length > 0;
    const isGrouped = groupsFromSelection().size > 0;
    contextMenu.querySelector('[data-action="copy"]').hidden = !hasSelection;
    contextMenu.querySelector('[data-action="duplicate"]').hidden = !hasSelection;
    contextMenu.querySelector('[data-action="front"]').hidden = !hasSelection;
    contextMenu.querySelector('[data-action="back"]').hidden = !hasSelection;
    contextMenu.querySelector('[data-action="delete"]').hidden = !hasSelection;
    contextMenu.querySelector('[data-action="group"]').hidden = !hasSelection || selectedItems().length < 2 || isGrouped;
    contextMenu.querySelector('[data-action="ungroup"]').hidden = !isGrouped;
    contextMenu.querySelector('[data-action="lock"]').hidden = !isGrouped;
    contextMenu.querySelector('[data-action="paste"]').hidden = !copiedElement;
}

function runContextAction(action, targets = []) {
    const items = connectedFields(targets);
    if (action === 'paste') pasteCopiedElements();
    if (!items.length && action !== 'paste') return;
    if (action === 'copy') copySelectedElements(items);
    if (action === 'duplicate') duplicateSelected(items);
    if (action === 'group') groupCurrentSelection();
    if (action === 'ungroup') ungroupCurrentSelection();
    if (action === 'lock') toggleCurrentGroupLock();
    if (action === 'front') {
        beginHistoryMutation();
        items.forEach(item => item.style.zIndex = String(Date.now() % 100000));
        finishHistoryMutation();
    }
    if (action === 'back') {
        beginHistoryMutation();
        items.forEach(item => item.style.zIndex = '0');
        finishHistoryMutation();
    }
    if (action === 'delete') deleteCurrent(items);
}

function copySelectedElements(targets = null) {
    const items = connectedFields(targets || selectedItems());
    if (!items.length) {
        alert('Select one or more elements before copying.');
        return;
    }
    try {
        copiedElement = captureFields(items);
    } catch (error) {
        alert(error.message);
    }
}

function connectedFields(fields) {
    return [...new Set(fields || [])].filter(field => field?.isConnected && field.classList.contains('html-field'));
}

function pasteCopiedElements() {
    if (!copiedElement) {
        alert('Copy or duplicate an element first.');
        return;
    }
    beginHistoryMutation();
    const copies = fieldsFromCopyData(copiedElement, 3);
    if (contextPastePoint && copies.length) {
        const pastedBox = elementPercentBounds(copies);
        const deltaX = contextPastePoint.x - ((pastedBox.left + pastedBox.right) / 2);
        const deltaY = contextPastePoint.y - ((pastedBox.top + pastedBox.bottom) / 2);
        copies.forEach(copy => {
            copy.style.left = `${parseFloat(copy.style.left || '0') + deltaX}%`;
            copy.style.top = `${parseFloat(copy.style.top || '0') + deltaY}%`;
        });
    }
    appendAndSelectCopies(copies);
    contextPastePoint = null;
    finishHistoryMutation();
}

function elementPercentBounds(elements) {
    const left = Math.min(...elements.map(item => parseFloat(item.style.left || '0')));
    const top = Math.min(...elements.map(item => parseFloat(item.style.top || '0')));
    const right = Math.max(...elements.map(item => parseFloat(item.style.left || '0') + parseFloat(item.style.width || '0')));
    const bottom = Math.max(...elements.map(item => parseFloat(item.style.top || '0') + parseFloat(item.style.height || '0')));
    return { left, top, right, bottom };
}

function captureFields(fields) {
    const images = {};
    const items = fields
        .filter(isCopyableField)
        .map((field, index) => fieldToItem(field, index, images));
    if (!items.length) {
        throw new Error('Nothing copyable is selected.');
    }
    return { items, images };
}

function isCopyableField(field) {
    if (!field || !field.dataset.kind) return false;
    if (field.dataset.kind === 'text') {
        const text = stripHtml(field.dataset.template || cleanFieldHtml(field)).trim();
        return text.length > 0;
    }
    if (field.dataset.kind === 'image') return Boolean(field.querySelector('img')?.src);
    if (field.dataset.kind === 'image-placeholder') return Boolean(field.dataset.variable);
    if (field.dataset.kind === 'rect') {
        const computed = getComputedStyle(field);
        const fill = rgbToHex(computed.backgroundColor);
        const borderWidth = parseFloat(computed.borderWidth || '0');
        return fill !== 'transparent' || borderWidth > 0;
    }
    return true;
}

function stripHtml(html) {
    const wrapper = document.createElement('div');
    wrapper.innerHTML = html || '';
    return wrapper.textContent || '';
}

function fieldsFromCopyData(copyData, offsetPercent) {
    const data = Array.isArray(copyData) ? { items: copyData, images: {} } : copyData;
    const groupMap = new Map();
    return (data.items || []).map(item => {
        const copyItem = structuredCloneSafe(item);
        const copy = fieldFromItem(copyItem, data.images || {});
        copy.style.left = `${parseFloat(copy.style.left || '0') + offsetPercent}%`;
        copy.style.top = `${parseFloat(copy.style.top || '0') + offsetPercent}%`;
        if (copy.dataset.group) {
            if (!groupMap.has(copy.dataset.group)) groupMap.set(copy.dataset.group, `group_${groupSerial++}`);
            copy.dataset.group = groupMap.get(copy.dataset.group);
        }
        copy.dataset.locked = 'false';
        copy.classList.remove('locked');
        return copy;
    });
}

function structuredCloneSafe(value) {
    if (window.structuredClone) return window.structuredClone(value);
    return JSON.parse(JSON.stringify(value));
}

function appendAndSelectCopies(copies) {
    clearSelection(false);
    copies.forEach(copy => {
        certificate.appendChild(copy);
        prepareField(copy);
        selectedFields.add(copy);
        selected = copy;
    });
    syncSelectionClasses();
    updateSelectionBox();
    selectedPanel.classList.toggle('hidden', !selected);
    renderVariableInputs();
    updatePreviewText();
}

function groupCurrentSelection() {
    const items = selectedItems();
    if (items.length < 2) {
        alert('Drag a selection box around two or more elements, then group them.');
        return;
    }
    beginHistoryMutation();
    const groupId = `group_${groupSerial++}`;
    items.forEach(item => {
        item.dataset.group = groupId;
        item.dataset.locked = 'false';
        item.classList.add('grouped');
    });
    selectFields(items);
    toggleGroupLock.textContent = 'Lock Group';
    updateContextMenuOptions();
    updateSelectionBox();
    finishHistoryMutation();
}

function ungroupCurrentSelection() {
    beginHistoryMutation();
    const groups = groupsFromSelection();
    selectedItems().forEach(item => {
        if (!groups.size || groups.has(item.dataset.group)) {
            delete item.dataset.group;
            item.dataset.locked = 'false';
            item.classList.remove('grouped', 'locked');
        }
    });
    toggleGroupLock.textContent = 'Lock Group';
    updateContextMenuOptions();
    finishHistoryMutation();
}

function toggleCurrentGroupLock() {
    const groups = groupsFromSelection();
    if (!groups.size) {
        if (selectedItems().length > 1) groupCurrentSelection();
        return;
    }
    beginHistoryMutation();
    const nextLocked = !currentGroupLocked();
    groups.forEach(groupId => {
        document.querySelectorAll(`.html-field[data-group="${CSS.escape(groupId)}"]`).forEach(item => {
            item.dataset.locked = nextLocked ? 'true' : 'false';
            item.classList.toggle('locked', nextLocked);
        });
    });
    toggleGroupLock.textContent = nextLocked ? 'Unlock Group' : 'Lock Group';
    finishHistoryMutation();
}

function groupsFromSelection() {
    return new Set(selectedItems().map(item => item.dataset.group).filter(Boolean));
}

function currentGroupLocked() {
    const groups = groupsFromSelection();
    if (!groups.size) return false;
    return [...groups].some(groupId => [...document.querySelectorAll(`.html-field[data-group="${CSS.escape(groupId)}"]`)].some(isLocked));
}

function isLocked(field) {
    return field?.dataset.locked === 'true';
}

function fileToDataUrl(file) {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(reader.result);
        reader.onerror = reject;
        reader.readAsDataURL(file);
    });
}

async function imageFileToBackground(file) {
    const dataUrl = await fileToDataUrl(file);
    const dimensions = await imageDimensions(dataUrl);
    return { dataUrl, ...dimensions };
}

function imageDimensions(dataUrl) {
    return new Promise((resolve, reject) => {
        const image = new Image();
        image.onload = () => resolve({
            width: image.naturalWidth,
            height: image.naturalHeight
        });
        image.onerror = () => reject(new Error('The selected image could not be read.'));
        image.src = dataUrl;
    });
}

async function pdfFirstPageToBackground(file) {
    if (!window.pdfjsLib) {
        throw new Error('PDF background support needs PDF.js to load.');
    }
    const bytes = new Uint8Array(await file.arrayBuffer());
    const pdf = await pdfjsLib.getDocument({ data: bytes }).promise;
    const page = await pdf.getPage(1);
    const baseViewport = page.getViewport({ scale: 1 });
    const targetWidth = 2800;
    const scale = Math.max(2, targetWidth / baseViewport.width);
    const viewport = page.getViewport({ scale });
    const canvas = document.createElement('canvas');
    canvas.width = Math.ceil(viewport.width);
    canvas.height = Math.ceil(viewport.height);
    const context = canvas.getContext('2d', { alpha: false });
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, canvas.width, canvas.height);
    await page.render({ canvasContext: context, viewport }).promise;
    return {
        dataUrl: canvas.toDataURL('image/png', 1),
        width: canvas.width,
        height: canvas.height
    };
}

function downloadUrl(url, filename) {
    const link = document.createElement('a');
    link.href = url;
    link.download = filename;
    document.body.appendChild(link);
    link.click();
    link.remove();
}

function escapeHtml(value) {
    return String(value || '').replace(/[&<>"']/g, char => ({
        '&': '&amp;',
        '<': '&lt;',
        '>': '&gt;',
        '"': '&quot;',
        "'": '&#039;'
    }[char]));
}

function rgbToHex(value) {
    const match = value.match(/\d+/g);
    if (!match) return '#111827';
    if (match.length >= 4 && Number(match[3]) === 0) return 'transparent';
    return `#${match.slice(0, 3).map(n => Number(n).toString(16).padStart(2, '0')).join('')}`;
}

function toTitle(value) {
    return value.replace(/[_-]+/g, ' ').replace(/\b\w/g, char => char.toUpperCase());
}

function normalizeFontName(value) {
    return String(value || 'Inter').split(',')[0].replace(/["']/g, '').trim();
}

function normalizeKey(value) {
    return String(value || '').trim().replace(/\s+/g, '_').replace(/[^a-zA-Z0-9_.-]/g, '');
}

function normalizeImageSource(value) {
    const text = String(value || '').trim();
    if (!text) return '';
    if (/^https?:\/\//i.test(text) || /^data:image\//i.test(text)) return text;
    if (/^[A-Za-z0-9+/=\s]+$/.test(text) && text.length > 40) {
        const compact = text.replace(/\s+/g, '');
        const mime = compact.startsWith('/9j/') ? 'image/jpeg'
            : compact.startsWith('iVBOR') ? 'image/png'
            : compact.startsWith('R0lGOD') ? 'image/gif'
            : compact.startsWith('UklGR') ? 'image/webp'
            : 'image/png';
        return `data:${mime};base64,${compact}`;
    }
    return text;
}

function round(value) {
    return Math.round(value * 10000) / 10000;
}

function normalizeLineHeight(field) {
    const computed = getComputedStyle(field);
    const raw = field.style.lineHeight || computed.lineHeight || '1.16';
    if (raw === 'normal') return 1.16;
    if (raw.endsWith('px')) {
        const font = parseFloat(computed.fontSize || field.style.fontSize || '18') || 18;
        return round(parseFloat(raw) / font);
    }
    return round(parseFloat(raw) || 1.16);
}

function cssJustify(value) {
    if (value === 'middle') return 'center';
    if (value === 'bottom') return 'flex-end';
    return 'flex-start';
}

function verticalFromJustify(value) {
    if (value === 'center') return 'middle';
    if (value === 'flex-end' || value === 'end') return 'bottom';
    return 'top';
}
