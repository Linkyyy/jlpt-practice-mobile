// Capture the site's programmatic <a download> clicks before it revokes the Blob.
(() => {
  if (window.top !== window || window.__jlptFileExport) return;
  window.__jlptFileExport = true;
  let port;
  let busy = false;
  window.addEventListener('message', event => {
    if (event.data === 'jlpt-export-port' && event.ports.length === 1) {
      port = event.ports[0];
    }
  });
  document.addEventListener('click', async event => {
    const link = event.target.closest('a[download]');
    if (!link || !port || !link.href.startsWith('blob:' + location.origin + '/')) return;
    event.preventDefault();
    if (busy) return;
    busy = true;
    const channel = port;
    try {
      const blob = await (await fetch(link.href)).blob();
      if (blob.size > 24 * 1024 * 1024 || !blob.size) throw Error('size');
      channel.postMessage(JSON.stringify({name: link.download, size: blob.size}));
      // Keep messages below the binder limit and avoid converting the entire export twice.
      const chunk = 96 * 1024;
      for (let i = 0; i < blob.size; i += chunk) {
        const data = await new Promise((resolve, reject) => {
          const reader = new FileReader();
          reader.onerror = reject;
          reader.onload = () => resolve(reader.result.split(',')[1]);
          reader.readAsDataURL(blob.slice(i, i + chunk));
        });
        channel.postMessage(data);
      }
    } catch (_) {
      channel.postMessage('!');
    } finally {
      busy = false;
    }
  }, true);
})();
