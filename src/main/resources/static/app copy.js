document.addEventListener('DOMContentLoaded', () => {
    const dropZone = document.getElementById('dropZone');
    const fileInput = document.getElementById('fileInput');
    const formSection = document.getElementById('formSection');
    const dynamicForm = document.getElementById('dynamicForm');
    const fieldCountBadge = document.getElementById('fieldCount');
    const btnGenerate = document.getElementById('btnGenerate');
    const loadingOverlay = document.getElementById('loadingOverlay');
    const loadingText = document.getElementById('loadingText');

    let currentBase64Template = null;
    let currentFields = [];

    // Drag and drop handlers
    dropZone.addEventListener('click', () => fileInput.click());

    dropZone.addEventListener('dragover', (e) => {
        e.preventDefault();
        dropZone.classList.add('dragover');
    });

    dropZone.addEventListener('dragleave', () => {
        dropZone.classList.remove('dragover');
    });

    dropZone.addEventListener('drop', (e) => {
        e.preventDefault();
        dropZone.classList.remove('dragover');
        
        if (e.dataTransfer.files.length > 0) {
            handleFile(e.dataTransfer.files[0]);
        }
    });

    fileInput.addEventListener('change', (e) => {
        if (e.target.files.length > 0) {
            handleFile(e.target.files[0]);
        }
    });

    async function handleFile(file) {
        if (file.type !== 'application/pdf') {
            alert('Please upload a valid PDF file.');
            return;
        }

        // Read file as base64 for later payload
        const reader = new FileReader();
        reader.onload = async (e) => {
            currentBase64Template = e.target.result.split(',')[1];
            
            // Upload to get schema
            const formData = new FormData();
            formData.append('file', file);

            showLoading("Extracting PDF schema...");
            try {
                const response = await fetch('/api/pdf/schema', {
                    method: 'POST',
                    body: formData
                });

                if (!response.ok) throw new Error(await response.text());
                
                const data = await response.json();
                renderForm(data.fields);
            } catch (err) {
                console.error(err);
                alert("Error extracting schema: " + err.message);
            } finally {
                hideLoading();
            }
        };
        reader.readAsDataURL(file);
    }

    function renderForm(fields) {
        currentFields = fields || [];
        dynamicForm.innerHTML = '';
        fieldCountBadge.textContent = `${currentFields.length} fields found`;

        if (currentFields.length === 0) {
            dynamicForm.innerHTML = '<p class="text-muted" style="grid-column: 1/-1; text-align: center;">No fields found in this PDF.</p>';
        } else {
            currentFields.forEach(field => {
                const group = document.createElement('div');
                group.className = 'form-group';

                const label = document.createElement('label');
                label.textContent = field.name || 'Unknown Field';
                label.htmlFor = 'field_' + field.name;

                let input;
                if (field.type === 'PDCheckBox' || field.type === 'PDCheckbox') {
                    input = document.createElement('input');
                    input.type = 'checkbox';
                    input.style.width = '1.5rem';
                    input.style.height = '1.5rem';
                    if (field.value && (field.value.toLowerCase() === 'yes' || field.value.toLowerCase() === 'true')) {
                        input.checked = true;
                    }
                } else if (field.type === 'PDImageField') {
                    input = document.createElement('input');
                    input.type = 'file';
                    input.accept = 'image/*';
                    input.className = 'form-control';
                } else if (field.type === 'PDSignatureField') {
                    // Signature Widget
                    input = document.createElement('div');
                    input.className = 'signature-widget';
                    
                    const tabs = document.createElement('div');
                    tabs.className = 'signature-tabs';
                    const tabType = document.createElement('div');
                    tabType.className = 'signature-tab active';
                    tabType.textContent = 'Type';
                    const tabDraw = document.createElement('div');
                    tabDraw.className = 'signature-tab';
                    tabDraw.textContent = 'Draw';
                    tabs.appendChild(tabType);
                    tabs.appendChild(tabDraw);
                    
                    const content = document.createElement('div');
                    content.className = 'signature-content';
                    
                    // Type Pane
                    const paneType = document.createElement('div');
                    paneType.className = 'signature-pane active';
                    const typeInput = document.createElement('input');
                    typeInput.type = 'text';
                    typeInput.className = 'form-control';
                    typeInput.placeholder = 'Type your name...';
                    if (field.value && !field.value.startsWith('data:image/')) {
                        typeInput.value = field.value;
                    }
                    const fontsGrid = document.createElement('div');
                    fontsGrid.className = 'signature-fonts-grid';
                    const fonts = ['Caveat', 'Pacifico', 'Dancing Script'];
                    let selectedFont = fonts[0];
                    
                    const updateFontPreviews = () => {
                        fontsGrid.innerHTML = '';
                        fonts.forEach(font => {
                            const preview = document.createElement('div');
                            preview.className = `font-preview ${font === selectedFont ? 'selected' : ''}`;
                            preview.style.fontFamily = `'${font}', cursive`;
                            preview.textContent = typeInput.value || 'Your Signature';
                            preview.onclick = () => {
                                selectedFont = font;
                                updateFontPreviews();
                                generateSignatureFromText();
                            };
                            fontsGrid.appendChild(preview);
                        });
                    };
                    
                    typeInput.addEventListener('input', () => {
                        updateFontPreviews();
                        generateSignatureFromText();
                    });
                    
                    paneType.appendChild(typeInput);
                    paneType.appendChild(fontsGrid);
                    updateFontPreviews();
                    
                    // Draw Pane
                    const paneDraw = document.createElement('div');
                    paneDraw.className = 'signature-pane';
                    const canvas = document.createElement('canvas');
                    canvas.className = 'signature-canvas';
                    canvas.width = 400;
                    canvas.height = 150;
                    const clearBtn = document.createElement('button');
                    clearBtn.type = 'button';
                    clearBtn.className = 'btn btn-sm btn-outline-secondary mt-1';
                    clearBtn.textContent = 'Clear';
                    clearBtn.style.padding = '0.25rem 0.5rem';
                    clearBtn.style.border = '1px solid #ccc';
                    clearBtn.style.backgroundColor = 'white';
                    
                    paneDraw.appendChild(canvas);
                    paneDraw.appendChild(clearBtn);
                    
                    content.appendChild(paneType);
                    content.appendChild(paneDraw);
                    input.appendChild(tabs);
                    input.appendChild(content);
                    
                    let activeMode = 'type';
                    tabType.onclick = () => {
                        tabType.classList.add('active'); tabDraw.classList.remove('active');
                        paneType.classList.add('active'); paneDraw.classList.remove('active');
                        activeMode = 'type'; generateSignatureFromText();
                    };
                    tabDraw.onclick = () => {
                        tabDraw.classList.add('active'); tabType.classList.remove('active');
                        paneDraw.classList.add('active'); paneType.classList.remove('active');
                        activeMode = 'draw';
                    };
                    
                    let ctx = canvas.getContext('2d');
                    let drawing = false;
                    function getPos(e) {
                        let rect = canvas.getBoundingClientRect();
                        let clientX = e.clientX || (e.touches && e.touches[0].clientX);
                        let clientY = e.clientY || (e.touches && e.touches[0].clientY);
                        return { x: (clientX - rect.left) * (canvas.width / rect.width), y: (clientY - rect.top) * (canvas.height / rect.height) };
                    }
                    function startDraw(e) { e.preventDefault(); drawing = true; let pos = getPos(e); ctx.beginPath(); ctx.moveTo(pos.x, pos.y); }
                    function drawLine(e) { if(!drawing) return; e.preventDefault(); let pos = getPos(e); ctx.lineTo(pos.x, pos.y); ctx.stroke(); }
                    function endDraw() { drawing = false; input.dataset.signature = canvas.toDataURL('image/png'); }
                    
                    canvas.addEventListener('mousedown', startDraw); canvas.addEventListener('mousemove', drawLine);
                    canvas.addEventListener('mouseup', endDraw); canvas.addEventListener('mouseout', endDraw);
                    canvas.addEventListener('touchstart', startDraw); canvas.addEventListener('touchmove', drawLine); canvas.addEventListener('touchend', endDraw);
                    
                    clearBtn.onclick = () => { ctx.clearRect(0, 0, canvas.width, canvas.height); input.dataset.signature = ''; };
                    
                    function generateSignatureFromText() {
                        if (activeMode !== 'type') return;
                        if (!typeInput.value.trim()) { input.dataset.signature = ''; return; }
                        let tmpCanvas = document.createElement('canvas');
                        tmpCanvas.width = 400; tmpCanvas.height = 150;
                        let tmpCtx = tmpCanvas.getContext('2d');
                        tmpCtx.font = `60px '${selectedFont}', cursive`;
                        tmpCtx.textBaseline = 'middle'; tmpCtx.textAlign = 'center'; tmpCtx.fillStyle = '#000000';
                        tmpCtx.fillText(typeInput.value, 200, 75);
                        input.dataset.signature = tmpCanvas.toDataURL('image/png');
                    }
                } else {
                    input = document.createElement('input');
                    input.type = 'text';
                    input.placeholder = field.type === 'PDRadioButton' ? 'Enter option (e.g. Choice1)' : 'Enter value...';
                    input.className = 'form-control';
                    if (field.value) {
                        input.value = field.value;
                    }
                }

                input.id = 'field_' + field.name;
                input.dataset.fieldName = field.name;
                input.dataset.fieldType = field.type;

                group.appendChild(label);
                group.appendChild(input);
                dynamicForm.appendChild(group);
            });
        }

        formSection.classList.remove('hidden');
        // Scroll to form smoothly
        formSection.scrollIntoView({ behavior: 'smooth' });
    }

    btnGenerate.addEventListener('click', async () => {
        if (!currentBase64Template) return;

        // Collect predefined values
        const predefinedSection = {};
        const elements = dynamicForm.querySelectorAll('[data-field-name]');
        
        const promises = Array.from(elements).map(async (el) => {
            const fieldName = el.dataset.fieldName;
            if (!fieldName) return;

            if (el.dataset.fieldType === 'PDSignatureField') {
                if (el.dataset.signature) {
                    let b64 = el.dataset.signature.split(',')[1];
                    predefinedSection[fieldName] = { value: b64, type: 'image' };
                }
            } else if (el.type === 'checkbox') {
                if (el.checked) {
                    predefinedSection[fieldName] = { value: 'Yes' };
                }
            } else if (el.type === 'file') {
                if (el.files.length > 0) {
                    const base64Img = await new Promise((resolve) => {
                        const reader = new FileReader();
                        reader.onload = (e) => resolve(e.target.result);
                        reader.readAsDataURL(el.files[0]);
                    });
                    predefinedSection[fieldName] = { value: base64Img, type: 'image' };
                }
            } else if (el.type === 'text') {
                if (el.value.trim() !== '') {
                    predefinedSection[fieldName] = { value: el.value.trim() };
                }
            }
        });

        await Promise.all(promises);

        const payload = {
            template: {
                base64: currentBase64Template
            },
            predefined: [predefinedSection],
            flattenAll: true
        };

        showLoading("Generating filled PDF...");
        try {
            const response = await fetch('/api/pdf/fill', {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json'
                },
                body: JSON.stringify(payload)
            });

            if (!response.ok) {
                const errJson = await response.json();
                throw new Error(errJson.error || "Failed to generate PDF");
            }

            // Download Blob
            const blob = await response.blob();
            const url = window.URL.createObjectURL(blob);
            const a = document.createElement('a');
            a.href = url;
            a.download = "filled_document.pdf";
            document.body.appendChild(a);
            a.click();
            window.URL.revokeObjectURL(url);
            document.body.removeChild(a);

        } catch (err) {
            console.error(err);
            alert("Error generating PDF: " + err.message);
        } finally {
            hideLoading();
        }
    });

    function showLoading(text) {
        loadingText.textContent = text;
        loadingOverlay.classList.remove('hidden');
    }

    function hideLoading() {
        loadingOverlay.classList.add('hidden');
    }
});
