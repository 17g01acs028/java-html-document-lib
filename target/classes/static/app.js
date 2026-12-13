const pdfjsLib = window['pdfjs-dist/build/pdf'];
pdfjsLib.GlobalWorkerOptions.workerSrc = 'https://cdnjs.cloudflare.com/ajax/libs/pdf.js/3.11.174/pdf.worker.min.js';

const state = {
    templates: [],
    fonts: [],
    current: null,
    pdf: null,
    pages: new Map(),
    selectedFieldKey: null,
    editingFieldKey: null,
    drawType: null,
    generationValues: {}
};

const els = {
    uploadForm: document.getElementById('uploadForm'),
    fileInput: document.getElementById('fileInput'),
    chooseFile: document.getElementById('chooseFile'),
    selectedFile: document.getElementById('selectedFile'),
    templateName: document.getElementById('templateName'),
    templateList: document.getElementById('templateList'),
    fontForm: document.getElementById('fontForm'),
    fontInput: document.getElementById('fontInput'),
    chooseFont: document.getElementById('chooseFont'),
    selectedFont: document.getElementById('selectedFont'),
    fontList: document.getElementById('fontList'),
    currentName: document.getElementById('currentName'),
    currentMeta: document.getElementById('currentMeta'),
    pdfViewer: document.getElementById('pdfViewer'),
    emptyState: document.getElementById('emptyState'),
    addTextField: document.getElementById('addTextField'),
    addParagraphField: document.getElementById('addParagraphField'),
    addDateField: document.getElementById('addDateField'),
    addImageField: document.getElementById('addImageField'),
    addCoverField: document.getElementById('addCoverField'),
    saveTemplate: document.getElementById('saveTemplate'),
    downloadEdited: document.getElementById('downloadEdited'),
    downloadAcro: document.getElementById('downloadAcro'),
    deleteField: document.getElementById('deleteField'),
    fieldEditor: document.getElementById('fieldEditor'),
    generationForm: document.getElementById('generationForm'),
    generatePdf: document.getElementById('generatePdf'),
    inlineFormatBar: document.getElementById('inlineFormatBar'),
    loadingOverlay: document.getElementById('loadingOverlay'),
    loadingText: document.getElementById('loadingText'),
    toast: document.getElementById('toast')
};

document.addEventListener('DOMContentLoaded', init);

function init() {
    bindEvents();
    loadTemplates();
    loadFonts();
}

function bindEvents() {
    els.chooseFile.addEventListener('click', () => els.fileInput.click());
    els.fileInput.addEventListener('change', () => {
        els.selectedFile.textContent = els.fileInput.files[0]?.name || '';
        if (!els.templateName.value && els.fileInput.files[0]) {
            els.templateName.value = els.fileInput.files[0].name.replace(/\.pdf$/i, '');
        }
    });
    els.uploadForm.addEventListener('submit', createTemplate);
    els.chooseFont.addEventListener('click', () => els.fontInput.click());
    els.fontInput.addEventListener('change', () => {
        els.selectedFont.textContent = els.fontInput.files[0]?.name || '';
    });
    els.fontForm.addEventListener('submit', uploadFont);
    els.addTextField.addEventListener('click', () => startDrawing('text'));
    els.addParagraphField.addEventListener('click', () => startDrawing('paragraph'));
    els.addDateField.addEventListener('click', () => startDrawing('date'));
    els.addImageField.addEventListener('click', () => startDrawing('image'));
    els.addCoverField.addEventListener('click', () => startDrawing('cover'));
    els.saveTemplate.addEventListener('click', saveCurrentTemplate);
    els.downloadEdited.addEventListener('click', downloadEditedPdf);
    els.downloadAcro.addEventListener('click', downloadAcroTemplate);
    els.deleteField.addEventListener('click', deleteSelectedField);
    els.generatePdf.addEventListener('click', generatePdf);
    document.addEventListener('selectionchange', debounce(updateInlineFormatBar, 80));
    document.addEventListener('pointerdown', hideFormatBarWhenOutside);
    els.inlineFormatBar?.querySelectorAll('[data-command]').forEach(button => {
        button.addEventListener('mousedown', event => {
            event.preventDefault();
            applyInlineCommand(button.dataset.command);
        });
    });
    document.addEventListener('keydown', event => {
        if ((event.key === 'Delete' || event.key === 'Backspace') && !event.target.closest('input, textarea, [contenteditable="true"]')) {
            deleteSelectedField();
        }
    });
    window.addEventListener('resize', debounce(() => {
        if (state.current) renderPdf();
    }, 200));
}

async function loadTemplates() {
    showLoading('Loading templates...');
    try {
        state.templates = await api('/api/templates');
        renderTemplateList();
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

async function loadFonts() {
    try {
        const data = await api('/api/fonts');
        state.fonts = data.fonts || [];
        renderFontList();
    } catch (err) {
        showToast(err.message, true);
    }
}

async function createTemplate(event) {
    event.preventDefault();
    const file = els.fileInput.files[0];
    if (!file) return showToast('Choose a PDF first.', true);

    const formData = new FormData();
    formData.append('file', file);
    formData.append('name', els.templateName.value || file.name.replace(/\.pdf$/i, ''));

    showLoading('Creating template...');
    try {
        const template = await api('/api/templates', { method: 'POST', body: formData });
        els.fileInput.value = '';
        els.templateName.value = '';
        els.selectedFile.textContent = '';
        await loadTemplates();
        await openTemplate(template.id);
        showToast('Template created.');
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

async function uploadFont(event) {
    event.preventDefault();
    const file = els.fontInput.files[0];
    if (!file) return showToast('Choose a font file first.', true);
    const formData = new FormData();
    formData.append('file', file);
    showLoading('Installing font...');
    try {
        await api('/api/fonts', { method: 'POST', body: formData });
        els.fontInput.value = '';
        els.selectedFont.textContent = '';
        await loadFonts();
        renderInspector();
        showToast('Font installed.');
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

function renderTemplateList() {
    els.templateList.innerHTML = '';
    if (!state.templates.length) {
        els.templateList.innerHTML = '<div class="muted-block">No templates yet.</div>';
        return;
    }
    state.templates.forEach(template => {
        const button = document.createElement('button');
        button.className = `template-item ${state.current?.id === template.id ? 'active' : ''}`;
        button.type = 'button';
        button.innerHTML = `<strong>${escapeHtml(template.name)}</strong><span>${template.fields?.length || 0} fields</span>`;
        button.addEventListener('click', () => openTemplate(template.id));
        els.templateList.appendChild(button);
    });
}

function renderFontList() {
    if (!els.fontList) return;
    els.fontList.innerHTML = state.fonts.length
        ? state.fonts.map(font => `<div class="font-item">${escapeHtml(font)}</div>`).join('')
        : '<div class="muted-block">No custom fonts installed.</div>';
}

async function openTemplate(id) {
    showLoading('Opening template...');
    try {
        state.current = await api(`/api/templates/${id}`);
        state.selectedFieldKey = null;
        state.generationValues = {};
        renderTemplateList();
        await renderPdf();
        renderInspector();
        renderGenerationForm();
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

async function renderPdf() {
    els.pdfViewer.innerHTML = '';
    state.pages.clear();
    if (!state.current?.templateBase64) {
        els.emptyState.classList.remove('hidden');
        return;
    }

    els.emptyState.classList.add('hidden');
    els.currentName.textContent = state.current.name;
    els.currentMeta.textContent = `${state.current.originalFileName || 'PDF'} - ${state.current.fields.length} fields`;

    const bytes = base64ToUint8(state.current.templateBase64);
    state.pdf = await pdfjsLib.getDocument({ data: bytes }).promise;
    const availableWidth = Math.max(420, els.pdfViewer.clientWidth - 32);
    const firstPage = await state.pdf.getPage(1);
    const firstViewport = firstPage.getViewport({ scale: 1 });
    const scale = Math.min(1.35, availableWidth / firstViewport.width);

    for (let pageNum = 1; pageNum <= state.pdf.numPages; pageNum++) {
        const page = await state.pdf.getPage(pageNum);
        const viewport = page.getViewport({ scale });
        const wrapper = document.createElement('div');
        wrapper.className = 'pdf-page';
        wrapper.dataset.page = pageNum - 1;
        wrapper.style.width = `${viewport.width}px`;
        wrapper.style.height = `${viewport.height}px`;

        const canvas = document.createElement('canvas');
        canvas.width = Math.floor(viewport.width);
        canvas.height = Math.floor(viewport.height);
        canvas.className = 'pdf-canvas';
        wrapper.appendChild(canvas);
        await page.render({ canvasContext: canvas.getContext('2d'), viewport }).promise;
        await renderTextHits(page, viewport, wrapper, pageNum - 1);

        wrapper.addEventListener('pointerdown', event => handlePagePointerDown(event, wrapper, viewport));
        els.pdfViewer.appendChild(wrapper);
        state.pages.set(pageNum - 1, { wrapper, viewport });
    }
    renderFieldOverlays();
}

async function renderTextHits(page, viewport, wrapper, pageIndex) {
    const text = await page.getTextContent();
    text.items
        .filter(item => item.str && item.str.trim().length > 1)
        .forEach(item => {
            const x = item.transform[4];
            const y = item.transform[5];
            const [left, baseline] = viewport.convertToViewportPoint(x, y);
            const width = Math.max(8, item.width * viewport.scale);
            const height = Math.max(8, (item.height || Math.abs(item.transform[3]) || 10) * viewport.scale);
            const hit = document.createElement('button');
            hit.type = 'button';
            hit.className = 'pdf-text-hit';
            hit.title = `Click to edit "${item.str.trim()}"`;
            hit.style.left = `${left}px`;
            hit.style.top = `${baseline - height}px`;
            hit.style.width = `${width}px`;
            hit.style.height = `${height}px`;
            hit.addEventListener('click', event => {
                event.stopPropagation();
                const viewRect = expandRect({ left, top: baseline - height, width, height }, 3);
                if (state.drawType === 'cover') {
                    const field = createField('cover', pageIndex, viewportRectToPdf(viewRect, viewport));
                    field.label = `Remove ${item.str.trim()}`;
                    state.current.fields.push(field);
                    state.selectedFieldKey = field.key;
                    stopDrawing();
                    renderFieldOverlays();
                    renderInspector();
                    renderGenerationForm();
                    return;
                }
                const field = createFieldFromTextItem(item, pageIndex, viewRect, viewport);
                state.current.fields.push(field);
                state.selectedFieldKey = field.key;
                state.editingFieldKey = field.key;
                renderFieldOverlays();
                renderInspector();
                renderGenerationForm();
                focusEditableField(field.key);
            });
            wrapper.appendChild(hit);
        });
}

function renderFieldOverlays() {
    document.querySelectorAll('.field-box').forEach(el => el.remove());
    if (!state.current) return;
    state.current.fields.forEach(field => {
        const pageInfo = state.pages.get(field.page);
        if (!pageInfo) return;
        const rect = pdfRectToViewport(field, pageInfo.viewport);
        const box = document.createElement('div');
        box.className = `field-box ${field.type} ${isEditableTextField(field) ? 'editable' : ''} ${field.coverOriginal ? 'covered' : ''} ${state.selectedFieldKey === field.key ? 'selected' : ''}`;
        box.dataset.key = field.key;
        box.style.left = `${rect.left}px`;
        box.style.top = `${rect.top}px`;
        box.style.width = `${rect.width}px`;
        box.style.height = `${rect.height}px`;
        if (isEditableTextField(field)) {
            box.appendChild(renderEditableSurface(field));
        } else if (field.type === 'cover') {
            box.innerHTML = `<span>Removed content</span>`;
        } else {
            box.innerHTML = `<span>${escapeHtml(field.label || field.key)}</span>`;
        }
        const moveHandle = document.createElement('b');
        moveHandle.className = 'field-move-handle';
        moveHandle.title = 'Drag to move';
        box.appendChild(moveHandle);
        const resizeHandle = document.createElement('i');
        resizeHandle.title = 'Resize';
        box.appendChild(resizeHandle);
        box.addEventListener('pointerdown', event => handleFieldPointerDown(event, field, pageInfo));
        pageInfo.wrapper.appendChild(box);
    });
}

function renderEditableSurface(field) {
    const surface = document.createElement('div');
    surface.className = 'field-edit-surface';
    surface.contentEditable = 'true';
    surface.spellcheck = false;
    surface.dataset.key = field.key;
    surface.style.fontSize = `${field.fontSize || 12}px`;
    surface.style.color = field.color || '#111827';
    surface.style.textAlign = field.alignment || 'left';
    surface.style.fontFamily = field.fontFamily || 'Helvetica, Arial, sans-serif';
    surface.innerHTML = markdownToEditableHtml(getFieldTextValue(field));
    surface.addEventListener('focus', () => {
        state.selectedFieldKey = field.key;
        state.editingFieldKey = field.key;
        renderInspector();
        showObjectActionBar(field);
    });
    surface.addEventListener('input', () => {
        syncEditableField(field, surface);
        renderGenerationForm();
    });
    surface.addEventListener('keydown', event => {
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'b') {
            event.preventDefault();
            applyInlineCommand('bold');
        }
    });
    surface.addEventListener('pointerdown', event => {
        event.stopPropagation();
        state.selectedFieldKey = field.key;
        state.editingFieldKey = field.key;
        renderInspector();
        showObjectActionBar(field);
    });
    return surface;
}

function startDrawing(type) {
    if (!state.current) return showToast('Open a template first.', true);
    state.drawType = type;
    document.body.dataset.mode = 'drawing';
    showToast(`Draw a ${type} field on the PDF.`);
}

function handlePagePointerDown(event, wrapper, viewport) {
    if (!state.drawType || event.target.closest('.field-box')) return;
    event.preventDefault();
    const pageIndex = Number(wrapper.dataset.page);
    const start = pointInElement(event, wrapper);
    const draft = document.createElement('div');
    draft.className = `field-box draft ${state.drawType}`;
    draft.style.left = `${start.x}px`;
    draft.style.top = `${start.y}px`;
    draft.style.width = '1px';
    draft.style.height = '1px';
    wrapper.appendChild(draft);

    const onMove = moveEvent => {
        const current = pointInElement(moveEvent, wrapper);
        const left = Math.min(start.x, current.x);
        const top = Math.min(start.y, current.y);
        draft.style.left = `${left}px`;
        draft.style.top = `${top}px`;
        draft.style.width = `${Math.abs(current.x - start.x)}px`;
        draft.style.height = `${Math.abs(current.y - start.y)}px`;
    };
    const onUp = upEvent => {
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        const end = pointInElement(upEvent, wrapper);
        draft.remove();
        const rect = normalizeRect(start, end);
        if (rect.width < 12 || rect.height < 8) {
            stopDrawing();
            return;
        }
        const pdfRect = viewportRectToPdf(rect, viewport);
        const field = createField(state.drawType, pageIndex, pdfRect);
        state.current.fields.push(field);
        state.selectedFieldKey = field.key;
        stopDrawing();
        renderFieldOverlays();
        renderInspector();
        renderGenerationForm();
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
}

function stopDrawing() {
    state.drawType = null;
    document.body.dataset.mode = '';
}

function handleFieldPointerDown(event, field, pageInfo) {
    state.selectedFieldKey = field.key;
    state.editingFieldKey = isEditableTextField(field) ? field.key : null;
    renderInspector();
    showObjectActionBar(field);

    if (event.target.closest('.field-edit-surface')) {
        return;
    }

    event.preventDefault();
    event.stopPropagation();
    renderFieldOverlays();

    const box = event.currentTarget;
    const isResize = event.target.tagName.toLowerCase() === 'i';
    const isMove = event.target.classList.contains('field-move-handle') || !isEditableTextField(field);
    if (!isResize && !isMove) return;
    const start = pointInElement(event, pageInfo.wrapper);
    const original = { x: field.x, y: field.y, width: field.width, height: field.height };

    const onMove = moveEvent => {
        const current = pointInElement(moveEvent, pageInfo.wrapper);
        const dx = current.x - start.x;
        const dy = current.y - start.y;

        if (isResize) {
            const originalView = pdfRectToViewport(original, pageInfo.viewport);
            const nextView = {
                left: originalView.left,
                top: originalView.top,
                width: Math.max(12, originalView.width + dx),
                height: Math.max(8, originalView.height + dy)
            };
            Object.assign(field, viewportRectToPdf(nextView, pageInfo.viewport));
        } else {
            const p1 = pageInfo.viewport.convertToPdfPoint(dx, dy);
            const p0 = pageInfo.viewport.convertToPdfPoint(0, 0);
            field.x = original.x + (p1[0] - p0[0]);
            field.y = original.y + (p1[1] - p0[1]);
        }
        const viewRect = pdfRectToViewport(field, pageInfo.viewport);
        box.style.left = `${viewRect.left}px`;
        box.style.top = `${viewRect.top}px`;
        box.style.width = `${viewRect.width}px`;
        box.style.height = `${viewRect.height}px`;
    };
    const onUp = () => {
        window.removeEventListener('pointermove', onMove);
        window.removeEventListener('pointerup', onUp);
        renderInspector();
    };
    window.addEventListener('pointermove', onMove);
    window.addEventListener('pointerup', onUp);
}

function createField(type, page, rect) {
    const count = state.current.fields.filter(field => field.type === type).length + 1;
    const key = `${type}_${count}`;
    const field = {
        key,
        label: toTitle(key),
        type,
        page,
        x: round(rect.x),
        y: round(rect.y),
        width: round(rect.width),
        height: round(rect.height),
        fontSize: type === 'date' ? 14 : 12,
        color: '#111827',
        backgroundColor: '#ffffff',
        alignment: type === 'paragraph' ? 'center' : 'left',
        coverOriginal: type !== 'cover',
        required: false
    };
    if (type === 'paragraph') {
        field.defaultValue = `{{${key}}}`;
    } else if (type === 'text') {
        field.defaultValue = `{{${key}}}`;
    } else if (type === 'date') {
        field.format = '{{value}}';
    }
    return field;
}

function createFieldFromTextItem(item, pageIndex, viewRect, viewport) {
    const pdfRect = viewportRectToPdf(viewRect, viewport);
    const rawText = item.str.trim();
    const type = rawText.includes(' ') || viewRect.width > 160 ? 'paragraph' : 'text';
    const field = createField(type, pageIndex, pdfRect);
    field.key = uniqueKey(normalizeKey(rawText).slice(0, 40) || field.key);
    field.label = rawText;
    field.defaultValue = rawText;
    field.fontSize = round(Math.max(6, Math.abs(item.transform?.[0] || item.height || pdfRect.height || 12)));
    field.alignment = viewRect.width > 120 ? 'center' : 'left';
    field.backgroundColor = '#ffffff';
    field.coverOriginal = true;
    return field;
}

function renderInspector() {
    const field = getSelectedField();
    els.deleteField.disabled = !field;
    if (!field) {
        els.fieldEditor.className = 'field-editor muted-block';
        els.fieldEditor.innerHTML = 'Select or draw a field.';
        return;
    }
    els.fieldEditor.className = 'field-editor';
    els.fieldEditor.innerHTML = `
        <label>Variable key<input class="input" data-prop="key" value="${escapeAttr(field.key)}"></label>
        <label>Label<input class="input" data-prop="label" value="${escapeAttr(field.label || '')}"></label>
        <label>Type<select class="input" data-prop="type">
            ${option('cover', field.type, 'Whiteout / remove')}
            ${option('text', field.type, 'Text')}
            ${option('paragraph', field.type, 'Paragraph with variables')}
            ${option('date', field.type, 'Date')}
            ${option('image', field.type, 'Image / logo')}
        </select></label>
        <label>Replacement value<textarea class="input textarea" data-prop="defaultValue" placeholder="Example: system implemented for {{customer_name}} by {{vendor_name}}">${escapeHtml(field.defaultValue || '')}</textarea></label>
        <label>Date format<input class="input" data-prop="format" value="${escapeAttr(field.format || '')}" placeholder="Issued this {{day}} day of {{month}} {{year}}."></label>
        <div class="grid-2">
            <label>Font size<input class="input" type="number" min="4" data-prop="fontSize" value="${field.fontSize || 12}"></label>
            <label>Page<input class="input" type="number" min="1" data-prop="pageDisplay" value="${field.page + 1}"></label>
        </div>
        <label>Alignment<select class="input" data-prop="alignment">
            ${option('left', field.alignment || 'left', 'Left')}
            ${option('center', field.alignment || 'left', 'Center')}
            ${option('right', field.alignment || 'left', 'Right')}
        </select></label>
        <label>Font family<select class="input" data-prop="fontFamily">
            ${option('', field.fontFamily || '', 'Helvetica')}
            ${state.fonts.map(font => option(font, field.fontFamily || '', font)).join('')}
        </select></label>
        <div class="grid-2">
            <label>Text color<input class="input" type="color" data-prop="color" value="${field.color || '#111827'}"></label>
            <label>Cover color<input class="input" type="color" data-prop="backgroundColor" value="${field.backgroundColor || '#ffffff'}"></label>
        </div>
        <label class="check-row"><input type="checkbox" data-prop="coverOriginal" ${field.coverOriginal ? 'checked' : ''}> Cover original PDF content</label>
        <label class="check-row"><input type="checkbox" data-prop="required" ${field.required ? 'checked' : ''}> Required variable</label>
    `;
    els.fieldEditor.querySelectorAll('[data-prop]').forEach(input => {
        input.addEventListener('input', () => updateSelectedField(input));
        input.addEventListener('change', () => updateSelectedField(input));
    });
}

function updateSelectedField(input) {
    const field = getSelectedField();
    if (!field) return;
    const prop = input.dataset.prop;
    const oldKey = field.key;
    if (prop === 'coverOriginal' || prop === 'required') field[prop] = input.checked;
    else if (prop === 'fontSize') field.fontSize = Number(input.value) || 12;
    else if (prop === 'pageDisplay') field.page = Math.max(0, Number(input.value) - 1);
    else field[prop] = input.value;
    if (prop === 'key') {
        field.key = normalizeKey(field.key);
        state.selectedFieldKey = field.key;
        if (state.generationValues[oldKey] && !state.generationValues[field.key]) {
            state.generationValues[field.key] = state.generationValues[oldKey];
            delete state.generationValues[oldKey];
        }
    }
    renderFieldOverlays();
    renderGenerationForm();
}

function renderGenerationForm() {
    const variables = getGenerationVariables();
    if (!variables.length) {
        els.generationForm.className = 'generation-form muted-block';
        els.generationForm.innerHTML = 'Saved fields will appear here.';
        return;
    }
    els.generationForm.className = 'generation-form';
    els.generationForm.innerHTML = '';
    variables.forEach(variable => {
        const label = document.createElement('label');
        label.textContent = variable.label;
        let input;
        if (variable.type === 'image') {
            input = document.createElement('input');
            input.type = 'file';
            input.accept = 'image/*';
            input.className = 'input';
            input.addEventListener('change', async () => {
                const file = input.files[0];
                state.generationValues[variable.key] = file ? await fileToDataUrl(file) : '';
            });
        } else {
            input = document.createElement('input');
            input.type = variable.type === 'date' ? 'date' : 'text';
            input.className = 'input';
            input.value = state.generationValues[variable.key] || '';
            input.addEventListener('input', () => {
                state.generationValues[variable.key] = input.value;
            });
        }
        label.appendChild(input);
        els.generationForm.appendChild(label);
    });
}

async function saveCurrentTemplate() {
    if (!state.current) return showToast('Open a template first.', true);
    showLoading('Saving template...');
    try {
        state.current.fields = state.current.fields.map(cleanField);
        state.current = await api(`/api/templates/${state.current.id}`, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(state.current)
        });
        await loadTemplates();
        renderInspector();
        renderGenerationForm();
        showToast('Template saved.');
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

function deleteSelectedField() {
    const field = getSelectedField();
    if (!field) return;
    state.current.fields = state.current.fields.filter(item => item.key !== field.key);
    delete state.generationValues[field.key];
    state.selectedFieldKey = null;
    renderFieldOverlays();
    renderInspector();
    renderGenerationForm();
}

function downloadAcroTemplate() {
    if (!state.current) return showToast('Open a template first.', true);
    window.location.href = `/api/templates/${state.current.id}/acro`;
}

function downloadEditedPdf() {
    if (!state.current) return showToast('Open a template first.', true);
    window.location.href = `/api/templates/${state.current.id}/edited`;
}

async function generatePdf() {
    if (!state.current) return showToast('Open a template first.', true);
    const values = { ...state.generationValues };
    state.current.fields.filter(field => field.type !== 'cover').forEach(field => {
        if (!(field.key in values)) values[field.key] = '';
    });
    showLoading('Generating PDF...');
    try {
        const response = await fetch(`/api/templates/${state.current.id}/generate`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ values, flatten: true, useAcroTemplate: false })
        });
        if (!response.ok) throw new Error(await response.text());
        const blob = await response.blob();
        downloadBlob(blob, `${state.current.name.replace(/[^a-z0-9._-]+/gi, '_')}_generated.pdf`);
    } catch (err) {
        showToast(err.message, true);
    } finally {
        hideLoading();
    }
}

function getGenerationVariables() {
    const fields = state.current?.fields?.filter(field => field.type !== 'cover') || [];
    const variables = [];
    const seen = new Set();
    fields.forEach(field => {
        const placeholders = extractPlaceholders(field.defaultValue);
        if (placeholders.length) {
            placeholders.forEach(name => {
                if (seen.has(name)) return;
                seen.add(name);
                variables.push({ key: name, label: toTitle(name), type: 'text' });
            });
            return;
        }
        if (seen.has(field.key)) return;
        seen.add(field.key);
        variables.push({ key: field.key, label: field.label || field.key, type: field.type });
    });
    return variables;
}

function isEditableTextField(field) {
    return ['text', 'paragraph', 'date'].includes(field.type);
}

function getFieldTextValue(field) {
    if (field.type === 'date') return field.format || '{{value}}';
    return field.defaultValue || '';
}

function setFieldTextValue(field, value) {
    if (field.type === 'date') field.format = value;
    else field.defaultValue = value;
}

function syncEditableField(field, surface) {
    setFieldTextValue(field, editableHtmlToMarkdown(surface.innerHTML));
    const placeholders = extractPlaceholders(getFieldTextValue(field));
    if (placeholders.length && (!field.key || /^text_|^paragraph_|^date_/.test(field.key))) {
        const oldKey = field.key;
        field.key = uniqueKey(placeholders[0]);
        field.label = toTitle(field.key);
        state.selectedFieldKey = field.key;
        state.editingFieldKey = field.key;
        surface.dataset.key = field.key;
        if (state.generationValues[oldKey] && !state.generationValues[field.key]) {
            state.generationValues[field.key] = state.generationValues[oldKey];
            delete state.generationValues[oldKey];
        }
    }
}

function focusEditableField(key) {
    requestAnimationFrame(() => {
        const surface = document.querySelector(`.field-edit-surface[data-key="${cssEscape(key)}"]`);
        if (!surface) return;
        surface.focus();
        const range = document.createRange();
        range.selectNodeContents(surface);
        range.collapse(false);
        const selection = window.getSelection();
        selection.removeAllRanges();
        selection.addRange(range);
        updateInlineFormatBar();
    });
}

function applyInlineCommand(command) {
    const field = getSelectedField();
    const surface = document.querySelector(`.field-edit-surface[data-key="${cssEscape(state.editingFieldKey || state.selectedFieldKey)}"]`);
    if (!field) return;
    if (command === 'deleteField') {
        deleteSelectedField();
        return;
    }
    if (command === 'removeObject') {
        convertSelectedFieldToCover();
        return;
    }
    if (!surface) return;
    surface.focus();
    document.execCommand(command, false, null);
    syncEditableField(field, surface);
    renderGenerationForm();
    updateInlineFormatBar();
}

function convertSelectedFieldToCover() {
    const field = getSelectedField();
    if (!field) return;
    field.type = 'cover';
    field.label = field.label || 'Removed content';
    field.defaultValue = '';
    field.format = '';
    field.coverOriginal = false;
    field.backgroundColor = '#ffffff';
    state.editingFieldKey = null;
    renderFieldOverlays();
    renderInspector();
    renderGenerationForm();
}

function updateInlineFormatBar() {
    if (!els.inlineFormatBar) return;
    const selection = window.getSelection();
    if (!selection || selection.rangeCount === 0 || selection.isCollapsed) {
        els.inlineFormatBar.classList.add('hidden');
        return;
    }
    const range = selection.getRangeAt(0);
    const surface = closestEditableSurface(range.commonAncestorContainer);
    if (!surface) {
        els.inlineFormatBar.classList.add('hidden');
        return;
    }
    const field = state.current?.fields?.find(item => item.key === surface.dataset.key);
    if (!field) return;
    state.selectedFieldKey = field.key;
    state.editingFieldKey = field.key;
    els.inlineFormatBar.classList.remove('object-mode');
    const rect = range.getBoundingClientRect();
    els.inlineFormatBar.style.left = `${Math.max(12, rect.left + rect.width / 2)}px`;
    els.inlineFormatBar.style.top = `${Math.max(12, rect.top - 42)}px`;
    els.inlineFormatBar.classList.remove('hidden');
}

function showObjectActionBar(field) {
    if (!els.inlineFormatBar || !field) return;
    const box = document.querySelector(`.field-box[data-key="${cssEscape(field.key)}"]`);
    if (!box) return;
    const rect = box.getBoundingClientRect();
    els.inlineFormatBar.style.left = `${Math.max(12, rect.left + rect.width / 2)}px`;
    els.inlineFormatBar.style.top = `${Math.max(12, rect.top - 42)}px`;
    els.inlineFormatBar.classList.add('object-mode');
    els.inlineFormatBar.classList.remove('hidden');
}

function hideFormatBarWhenOutside(event) {
    if (event.target.closest('.inline-format-bar') || event.target.closest('.field-edit-surface')) return;
    els.inlineFormatBar?.classList.add('hidden');
}

function closestEditableSurface(node) {
    const element = node.nodeType === Node.ELEMENT_NODE ? node : node.parentElement;
    return element?.closest?.('.field-edit-surface') || null;
}

function markdownToEditableHtml(value) {
    return String(value || '')
        .split('\n')
        .map(line => {
            const html = escapeHtml(line)
                .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
                .replace(/(^|[^*])\*([^*]+)\*/g, '$1<em>$2</em>');
            return `<div>${html || '<br>'}</div>`;
        })
        .join('');
}

function editableHtmlToMarkdown(html) {
    const container = document.createElement('div');
    container.innerHTML = html || '';
    container.querySelectorAll('strong,b').forEach(node => {
        node.replaceWith(document.createTextNode(`**${node.textContent}**`));
    });
    container.querySelectorAll('i,em').forEach(node => {
        node.replaceWith(document.createTextNode(`*${node.textContent}*`));
    });
    container.querySelectorAll('div,p,br').forEach(node => {
        if (node.nodeName === 'BR') node.replaceWith(document.createTextNode('\n'));
        else node.appendChild(document.createTextNode('\n'));
    });
    return container.textContent.replace(/\n{3,}/g, '\n\n').trim();
}

function cssEscape(value) {
    if (window.CSS?.escape) return CSS.escape(value);
    return String(value).replace(/["\\]/g, '\\$&');
}

function extractPlaceholders(value) {
    const text = String(value || '');
    const matches = text.matchAll(/\{\{\s*([a-zA-Z0-9_.-]+)\s*\}\}/g);
    return Array.from(matches, match => match[1]);
}

function getSelectedField() {
    return state.current?.fields?.find(field => field.key === state.selectedFieldKey);
}

function pdfRectToViewport(field, viewport) {
    const rect = viewport.convertToViewportRectangle([field.x, field.y, field.x + field.width, field.y + field.height]);
    const left = Math.min(rect[0], rect[2]);
    const top = Math.min(rect[1], rect[3]);
    return { left, top, width: Math.abs(rect[2] - rect[0]), height: Math.abs(rect[3] - rect[1]) };
}

function viewportRectToPdf(rect, viewport) {
    const p1 = viewport.convertToPdfPoint(rect.left, rect.top);
    const p2 = viewport.convertToPdfPoint(rect.left + rect.width, rect.top + rect.height);
    return {
        x: round(Math.min(p1[0], p2[0])),
        y: round(Math.min(p1[1], p2[1])),
        width: round(Math.abs(p2[0] - p1[0])),
        height: round(Math.abs(p2[1] - p1[1]))
    };
}

function pointInElement(event, element) {
    const rect = element.getBoundingClientRect();
    return { x: event.clientX - rect.left, y: event.clientY - rect.top };
}

function normalizeRect(a, b) {
    return {
        left: Math.min(a.x, b.x),
        top: Math.min(a.y, b.y),
        width: Math.abs(a.x - b.x),
        height: Math.abs(a.y - b.y)
    };
}

function expandRect(rect, amount) {
    return {
        left: rect.left - amount,
        top: rect.top - amount,
        width: rect.width + amount * 2,
        height: rect.height + amount * 2
    };
}

async function api(url, options = {}) {
    const response = await fetch(url, options);
    if (!response.ok) {
        let text = await response.text();
        try {
            text = JSON.parse(text).error || text;
        } catch (e) {}
        throw new Error(text || response.statusText);
    }
    if (response.status === 204) return null;
    return response.json();
}

function fileToDataUrl(file) {
    return new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(reader.result);
        reader.onerror = reject;
        reader.readAsDataURL(file);
    });
}

function base64ToUint8(base64) {
    const binary = atob(base64.includes(',') ? base64.split(',').pop() : base64);
    const bytes = new Uint8Array(binary.length);
    for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
    return bytes;
}

function cleanField(field) {
    return {
        ...field,
        key: normalizeKey(field.key),
        x: round(field.x),
        y: round(field.y),
        width: round(field.width),
        height: round(field.height),
        fontSize: Number(field.fontSize) || 12,
        page: Math.max(0, Number(field.page) || 0)
    };
}

function normalizeKey(value) {
    return String(value || '').trim().replace(/\s+/g, '_').replace(/[^a-zA-Z0-9_.-]/g, '');
}

function uniqueKey(base) {
    const clean = normalizeKey(base) || 'field';
    const keys = new Set((state.current?.fields || []).map(field => field.key));
    if (!keys.has(clean)) return clean;
    let index = 2;
    while (keys.has(`${clean}_${index}`)) index += 1;
    return `${clean}_${index}`;
}

function option(value, selected, label) {
    return `<option value="${value}" ${value === selected ? 'selected' : ''}>${label}</option>`;
}

function toTitle(value) {
    return value.replace(/[_-]+/g, ' ').replace(/\b\w/g, letter => letter.toUpperCase());
}

function round(value) {
    return Math.round(value * 100) / 100;
}

function debounce(fn, wait) {
    let timer;
    return (...args) => {
        clearTimeout(timer);
        timer = setTimeout(() => fn(...args), wait);
    };
}

function downloadBlob(blob, filename) {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    URL.revokeObjectURL(url);
    a.remove();
}

function showLoading(text) {
    els.loadingText.textContent = text;
    els.loadingOverlay.classList.remove('hidden');
}

function hideLoading() {
    els.loadingOverlay.classList.add('hidden');
}

function showToast(message, isError = false) {
    els.toast.textContent = message;
    els.toast.className = `toast ${isError ? 'error' : ''}`;
    clearTimeout(showToast._timer);
    showToast._timer = setTimeout(() => els.toast.classList.add('hidden'), 3000);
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

function escapeAttr(value) {
    return escapeHtml(value).replace(/"/g, '&quot;');
}
