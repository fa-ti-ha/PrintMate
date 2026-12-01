// All quotations come from the same pricing service that creates the final order.
async function printmateRequest(url, options = {}) {
  const token = document.querySelector('meta[name="_csrf"]')?.content;
  const header = document.querySelector('meta[name="_csrf_header"]')?.content;
  options.headers = {Accept: 'application/json', ...options.headers};
  if (token && header) options.headers[header] = token;
  const response = await fetch(url, options);
  let result;
  try { result = await response.json(); } catch { throw new Error('The server could not process the request. Please try again.'); }
  if (!response.ok || !result.success) throw new Error(result.message || 'Please check your settings and try again.');
  return result.data;
}
const pmMoney = value => Number(value).toFixed(2) + ' BDT';
document.addEventListener('DOMContentLoaded', () => {
  document.querySelectorAll('.pm-navbar a.nav-link').forEach(link => {
    if (link.pathname === location.pathname) { link.classList.add('active'); link.setAttribute('aria-current', 'page'); }
  });
  document.querySelectorAll('.toggle-password').forEach(button => button.addEventListener('click', () => {
    const input = document.querySelector(button.dataset.target);
    input.type = input.type === 'password' ? 'text' : 'password';
    button.setAttribute('aria-label', input.type === 'password' ? 'Show password' : 'Hide password');
  }));
  const wizard = document.getElementById('orderWizardForm');
  if (wizard) {
    const byId = id => document.getElementById(id);
    const submit = byId('submitOrderBtn');
    let pages = 0, uploadVersion = 0, quoteVersion = 0, timer;
    const settings = ['wizardColorMode', 'wizardPaperSize', 'wizardPrintSides', 'wizardCopies', 'pageStartInput', 'pageEndInput'];
    function invalidateQuote() {
      quoteVersion++;
      clearTimeout(timer);
      submit.disabled = true;
      byId('quoteFinalPrice').textContent = '—';
    }
    async function quote() {
      invalidateQuote();
      const version = quoteVersion;
      byId('quoteError').textContent = '';
      if (!pages) return;
      if (!settings.every(id => byId(id).checkValidity())) {
        byId('quoteError').textContent = 'Choose a valid page range and 1–100 copies.';
        return;
      }
      const request = {colorMode: byId('wizardColorMode').value, paperSize: byId('wizardPaperSize').value,
        printSides: byId('wizardPrintSides').value, copies: Number(byId('wizardCopies').value),
        pageStart: Number(byId('pageStartInput').value), pageEnd: Number(byId('pageEndInput').value), totalPdfPages: pages};
      try {
        const data = await printmateRequest('/api/pricing/quote', {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(request)});
        if (version !== quoteVersion) return;
        byId('quotePages').textContent = data.selectedPageCount + ' × ' + data.copies;
        byId('quoteBaseRate').textContent = pmMoney(data.unitPrice);
        byId('quoteSubtotal').textContent = pmMoney(data.subtotal);
        byId('quoteDiscount').textContent = '−' + pmMoney(data.discountAmount);
        byId('quoteFinalPrice').textContent = pmMoney(data.totalPrice);
        byId('quoteBadge').textContent = data.appliedStrategy === 'BULK_DISCOUNT' ? 'Volume discount included' : 'Current shop rate';
        submit.disabled = false;
      } catch (error) { if (version === quoteVersion) byId('quoteError').textContent = error.message; }
    }
    async function upload(file) {
      if (byId('existingDocumentSelect')) byId('existingDocumentSelect').value = '';
      const version = ++uploadVersion;
      invalidateQuote(); pages = 0; byId('documentId').value = ''; byId('fileInfoBox').classList.add('d-none');
      if (!file) { byId('uploadStatus').textContent = 'No document selected.'; return; }
      if (!file.name.toLowerCase().endsWith('.pdf') || file.size > 25 * 1024 * 1024 || !file.size) {
        byId('uploadStatus').textContent = 'Choose a nonempty PDF file up to 25 MB.'; return;
      }
      byId('uploadStatus').textContent = 'Uploading and checking your PDF…';
      const form = new FormData(); form.append('file', file);
      try {
        const document = await printmateRequest('/api/documents', {method: 'POST', body: form});
        if (version !== uploadVersion) return;
        pages = document.pageCount;
        byId('documentId').value = document.id;
        byId('selectedFileName').textContent = document.originalFilename;
        byId('selectedFileSize').textContent = pages + ' pages · ' + (document.fileSize / 1024 / 1024).toFixed(2) + ' MB';
        byId('fileInfoBox').classList.remove('d-none');
        byId('uploadStatus').textContent = 'PDF checked. ' + pages + ' pages available.';
        byId('pageStartInput').value = 1; byId('pageEndInput').value = pages;
        byId('pageStartInput').max = pages; byId('pageEndInput').max = pages;
        quote();
      } catch (error) { if (version === uploadVersion) byId('uploadStatus').textContent = error.message; }
    }
    byId('pdfFileInput').addEventListener('change', event => upload(event.target.files[0]));
    byId('existingDocumentSelect')?.addEventListener('change', async event => {
      const version = ++uploadVersion;
      invalidateQuote(); pages = 0; byId('documentId').value = ''; byId('pdfFileInput').value = '';
      byId('fileInfoBox').classList.add('d-none');
      if (!event.target.value) { byId('uploadStatus').textContent = 'No document selected.'; return; }
      try {
        const document = await printmateRequest('/api/documents/' + event.target.value);
        if (version !== uploadVersion) return;
        pages = document.pageCount; byId('documentId').value = document.id;
        byId('selectedFileName').textContent = document.originalFilename;
        byId('selectedFileSize').textContent = pages + ' pages';
        byId('fileInfoBox').classList.remove('d-none');
        byId('uploadStatus').textContent = 'Document selected. ' + pages + ' pages available.';
        byId('pageStartInput').value = 1; byId('pageEndInput').value = pages;
        byId('pageStartInput').max = pages; byId('pageEndInput').max = pages; quote();
      } catch (error) { if (version === uploadVersion) byId('uploadStatus').textContent = error.message; }
    });
    const dropzone = byId('pdfDropzone');
    ['dragover', 'dragleave', 'drop'].forEach(type => dropzone.addEventListener(type, event => {
      event.preventDefault(); dropzone.classList.toggle('dragging', type === 'dragover');
      if (type === 'drop') upload(event.dataTransfer.files[0]);
    }));
    settings.forEach(id => byId(id).addEventListener('input', () => { invalidateQuote(); timer = setTimeout(quote, 200); }));
    wizard.addEventListener('submit', event => {
      if (!pages || submit.disabled || !wizard.checkValidity()) { event.preventDefault(); wizard.reportValidity(); return; }
      submit.disabled = true; submit.textContent = 'Placing your order…';
    });
  }
  const calculator = document.getElementById('homeCalculator');
  if (calculator) {
    let version = 0, timer;
    async function update() {
      const current = ++version;
      const total = document.getElementById('calcTotalPrice'); total.textContent = 'Calculating…';
      if (!calculator.checkValidity()) { total.textContent = 'Check your settings'; return; }
      const data = new FormData(calculator);
      try {
        const result = await printmateRequest('/api/pricing/quote', {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({
          colorMode: data.get('colorMode'), paperSize: data.get('paperSize'), printSides: data.get('printSides'),
          pageStart: 1, pageEnd: Number(data.get('pages')), totalPdfPages: Number(data.get('pages')), copies: Number(data.get('copies'))})});
        if (current !== version) return;
        total.textContent = pmMoney(result.totalPrice);
        document.getElementById('calcBreakdown').textContent = result.billablePages + ' printed pages · ' + (Number(result.discountAmount) ? 'Volume discount included' : 'Standard rate');
      } catch (error) { if (current === version) { total.textContent = 'Quote unavailable'; document.getElementById('calcBreakdown').textContent = error.message; } }
    }
    calculator.addEventListener('input', () => { version++; clearTimeout(timer); timer = setTimeout(update, 200); });
    calculator.addEventListener('submit', event => event.preventDefault()); update();
  }
  document.querySelectorAll('[data-notification-read]').forEach(button => button.addEventListener('click', async () => {
    try { await printmateRequest('/api/notifications/' + button.dataset.notificationRead + '/read', {method:'PATCH'}); location.reload(); }
    catch (error) { button.textContent = error.message; }
  }));
  document.querySelectorAll('[data-document-rename]').forEach(form => form.addEventListener('submit', async event => {
    event.preventDefault();
    const status = document.getElementById('documentActionStatus');
    try {
      await printmateRequest('/api/documents/' + form.dataset.documentRename, {method:'PUT', headers:{'Content-Type':'application/json'}, body:JSON.stringify({filename: new FormData(form).get('filename')})});
      location.reload();
    } catch (error) { status.textContent = error.message; }
  }));
  document.querySelectorAll('[data-document-delete]').forEach(button => button.addEventListener('click', async () => {
    if (!confirm('Delete this unused PDF from your library?')) return;
    const status = document.getElementById('documentActionStatus');
    button.disabled = true;
    try {
      const headers = {}; headers[document.querySelector('meta[name="_csrf_header"]').content] = document.querySelector('meta[name="_csrf"]').content;
      const response = await fetch('/api/documents/' + button.dataset.documentDelete, {method:'DELETE',headers});
      if (!response.ok) throw new Error((await response.json()).message || 'Unable to delete document.');
      location.reload();
    } catch (error) { status.textContent = error.message; button.disabled = false; }
  }));
});
