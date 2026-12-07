(function () {
  'use strict';

  const editor = document.getElementById('studio-editor');
  let isComposing = false;
  let suppressOutgoing = false;
  let currentPreferences = {
    fontId: 'noto_nastaliq_urdu',
    fontSizeSp: 19,
    lineSpacingMultiplier: 1.75,
    paragraphSpacingDp: 12,
    horizontalMarginDp: 20,
    defaultDir: 'auto'
  };

  const FONT_MAP = {
    noto_nastaliq_urdu: "'NotoNastaliqUrdu', 'NotoNaskhArabic', serif",
    noto_naskh_arabic: "'NotoNaskhArabic', serif",
    playfair_display: "'PlayfairDisplay', serif",
    inter: "'Inter', sans-serif"
  };

  function generateId() {
    return 'blk_' + Date.now().toString(36) + '_' + Math.random().toString(36).slice(2, 8);
  }

  function applyTheme(bgHex, inkHex, mutedHex, goldHex, cardHex) {
    const root = document.documentElement;
    root.style.setProperty('--bg', bgHex);
    root.style.setProperty('--ink', inkHex);
    root.style.setProperty('--muted', mutedHex);
    root.style.setProperty('--gold', goldHex);
    root.style.setProperty('--card', cardHex);
  }

  function applyPreferences(attrs) {
    if (!attrs) return;
    currentPreferences = Object.assign({}, currentPreferences, attrs);
    const root = document.documentElement;
    root.style.setProperty('--font-family', FONT_MAP[currentPreferences.fontId] || FONT_MAP.noto_nastaliq_urdu);
    root.style.setProperty('--font-size', (currentPreferences.fontSizeSp || 19) + 'px');
    root.style.setProperty('--line-height', String(currentPreferences.lineSpacingMultiplier || 1.75));
    root.style.setProperty('--para-spacing', (currentPreferences.paragraphSpacingDp || 12) + 'px');
    root.style.setProperty('--h-margin', (currentPreferences.horizontalMarginDp || 20) + 'px');
  }

  function renderTextNodeWithMarks(container, inlineContent) {
    if (!Array.isArray(inlineContent) || inlineContent.length === 0) {
      container.appendChild(document.createElement('br'));
      return;
    }
    inlineContent.forEach(function (item) {
      if (item.type === 'hardBreak') {
        container.appendChild(document.createElement('br'));
        return;
      }
      if (item.type !== 'text') return;
      let node = document.createTextNode(item.text || '');
      const marks = Array.isArray(item.marks) ? item.marks : [];
      marks.forEach(function (mark) {
        let wrap = null;
        if (mark.type === 'bold') wrap = document.createElement('strong');
        else if (mark.type === 'italic') wrap = document.createElement('em');
        else if (mark.type === 'underline') wrap = document.createElement('u');
        else if (mark.type === 'textStyle' && mark.attrs && mark.attrs.color) {
          wrap = document.createElement('span');
          wrap.style.color = mark.attrs.color;
        } else if (mark.type === 'highlight' && mark.attrs && mark.attrs.color) {
          wrap = document.createElement('mark');
          wrap.style.backgroundColor = mark.attrs.color;
          wrap.style.color = 'inherit';
        } else if (mark.type === 'link' && mark.attrs && mark.attrs.href) {
          wrap = document.createElement('a');
          wrap.setAttribute('href', mark.attrs.href);
          wrap.style.color = 'var(--gold)';
        }
        if (wrap) {
          wrap.appendChild(node);
          node = wrap;
        }
      });
      container.appendChild(node);
    });
  }

  function applyBlockStyling(el, attrs) {
    if (!attrs) return;
    el.dataset.blockId = attrs.id || generateId();
    el.setAttribute('dir', attrs.dir || currentPreferences.defaultDir || 'auto');
    if (attrs.textAlign && attrs.textAlign !== 'start') {
      el.style.textAlign = attrs.textAlign;
    }
    if (attrs.fontId && FONT_MAP[attrs.fontId]) {
      el.style.fontFamily = FONT_MAP[attrs.fontId];
      el.dataset.fontId = attrs.fontId;
    }
    if (attrs.fontSizeSp) {
      el.style.fontSize = attrs.fontSizeSp + 'px';
      el.dataset.fontSizeSp = String(attrs.fontSizeSp);
    }
  }

  function createEditableBlock(tagName, attrs, inlineContent) {
    const el = document.createElement(tagName);
    el.className = 'iv-block';
    applyBlockStyling(el, attrs);
    renderTextNodeWithMarks(el, inlineContent);
    return el;
  }

  function encodeSrcForAppAssets(src) {
    if (!src) return '';
    if (src.startsWith('https://')) return src;
    const filename = src.split('/').pop();
    return 'https://appassets.androidplatform.net/attachments/' + encodeURIComponent(filename);
  }

  function setDocumentJson(rawJson) {
    if (isComposing) return;
    let doc;
    try {
      doc = typeof rawJson === 'string' ? JSON.parse(rawJson) : rawJson;
    } catch (e) {
      return;
    }
    if (!doc || doc.type !== 'doc') return;

    suppressOutgoing = true;
    applyPreferences(doc.attrs || {});
    editor.innerHTML = '';

    const nodes = Array.isArray(doc.content) ? doc.content : [];
    nodes.forEach(function (node) {
      if (node.type === 'heading') {
        const level = Math.min(4, Math.max(1, (node.attrs && node.attrs.level) || 1));
        editor.appendChild(createEditableBlock('h' + level, node.attrs, node.content));
      } else if (node.type === 'paragraph') {
        editor.appendChild(createEditableBlock('p', node.attrs, node.content));
      } else if (node.type === 'blockquote') {
        const firstChild = (node.content && node.content[0]) || node;
        editor.appendChild(createEditableBlock('blockquote', firstChild.attrs || node.attrs, firstChild.content));
      } else if (node.type === 'bulletList' || node.type === 'orderedList') {
        const listEl = document.createElement(node.type === 'bulletList' ? 'ul' : 'ol');
        listEl.className = 'iv-list';
        (node.content || []).forEach(function (li) {
          const p = (li.content && li.content[0]) || li;
          const liEl = createEditableBlock('li', p.attrs, p.content);
          listEl.appendChild(liEl);
        });
        editor.appendChild(listEl);
      } else if (node.type === 'image') {
        const attrs = node.attrs || {};
        const fig = document.createElement('figure');
        fig.className = 'iv-figure';
        fig.contentEditable = 'false';
        fig.dataset.blockId = attrs.id || generateId();
        fig.dataset.rawSrc = attrs.src || '';
        const img = document.createElement('img');
        img.src = encodeSrcForAppAssets(attrs.src || '');
        img.alt = attrs.caption || 'Manuscript image';
        fig.appendChild(img);
        if (attrs.caption) {
          const cap = document.createElement('figcaption');
          cap.className = 'iv-caption';
          cap.textContent = attrs.caption;
          fig.appendChild(cap);
        }
        editor.appendChild(fig);
      } else if (node.type === 'pageBreak' || node.type === 'horizontalRule') {
        const pb = document.createElement('div');
        pb.className = 'iv-page-break';
        pb.contentEditable = 'false';
        pb.dataset.blockId = (node.attrs && node.attrs.id) || generateId();
        pb.textContent = 'Page Break';
        editor.appendChild(pb);
      }
    });

    if (editor.children.length === 0) {
      editor.appendChild(createEditableBlock('p', { id: generateId(), dir: currentPreferences.defaultDir }, []));
    }
    suppressOutgoing = false;
  }

  function extractMarksFromElement(el) {
    const marks = [];
    let cur = el;
    while (cur && cur !== editor && !cur.classList.contains('iv-block')) {
      const tag = cur.tagName ? cur.tagName.toLowerCase() : '';
      if (tag === 'strong' || tag === 'b') marks.push({ type: 'bold' });
      else if (tag === 'em' || tag === 'i') marks.push({ type: 'italic' });
      else if (tag === 'u') marks.push({ type: 'underline' });
      else if (tag === 'mark' && cur.style.backgroundColor) {
        marks.push({ type: 'highlight', attrs: { color: cur.style.backgroundColor } });
      } else if (tag === 'a' && cur.getAttribute('href')) {
        marks.push({ type: 'link', attrs: { href: cur.getAttribute('href') } });
      } else if (cur.style && cur.style.color) {
        marks.push({ type: 'textStyle', attrs: { color: cur.style.color } });
      }
      cur = cur.parentElement;
    }
    return marks;
  }

  function collectInlineContent(blockEl) {
    const walker = document.createTreeWalker(blockEl, NodeFilter.SHOW_TEXT | NodeFilter.SHOW_ELEMENT, null);
    const items = [];
    let n = walker.nextNode();
    while (n) {
      if (n.nodeType === Node.TEXT_NODE && n.nodeValue) {
        const marks = extractMarksFromElement(n.parentElement);
        const textObj = { type: 'text', text: n.nodeValue };
        if (marks.length > 0) textObj.marks = marks;
        items.push(textObj);
      } else if (n.nodeType === Node.ELEMENT_NODE && n.tagName.toLowerCase() === 'br') {
        if (items.length > 0) items.push({ type: 'hardBreak' });
      }
      n = walker.nextNode();
    }
    return items;
  }

  function buildAttrsFromElement(el, extra) {
    const attrs = Object.assign(
      {
        id: el.dataset.blockId || generateId(),
        dir: el.getAttribute('dir') || 'auto',
        textAlign: (el.style && el.style.textAlign) || 'start'
      },
      extra || {}
    );
    if (el.dataset.fontId) attrs.fontId = el.dataset.fontId;
    if (el.dataset.fontSizeSp) attrs.fontSizeSp = Number(el.dataset.fontSizeSp);
    return attrs;
  }

  function serializeDocument() {
    const content = [];
    Array.from(editor.children).forEach(function (child) {
      const tag = child.tagName ? child.tagName.toLowerCase() : '';
      if (child.classList.contains('iv-page-break')) {
        content.push({ type: 'pageBreak', attrs: { id: child.dataset.blockId || generateId() } });
      } else if (child.classList.contains('iv-figure')) {
        const capEl = child.querySelector('figcaption');
        content.push({
          type: 'image',
          attrs: {
            id: child.dataset.blockId || generateId(),
            src: child.dataset.rawSrc || '',
            caption: capEl ? capEl.textContent : ''
          }
        });
      } else if (tag === 'ul' || tag === 'ol') {
        const items = Array.from(child.querySelectorAll(':scope > li')).map(function (li) {
          return {
            type: 'listItem',
            content: [
              {
                type: 'paragraph',
                attrs: buildAttrsFromElement(li),
                content: collectInlineContent(li)
              }
            ]
          };
        });
        content.push({ type: tag === 'ul' ? 'bulletList' : 'orderedList', content: items });
      } else if (/^h[1-4]$/.test(tag)) {
        content.push({
          type: 'heading',
          attrs: buildAttrsFromElement(child, { level: Number(tag[1]) }),
          content: collectInlineContent(child)
        });
      } else if (tag === 'blockquote') {
        content.push({
          type: 'blockquote',
          attrs: buildAttrsFromElement(child),
          content: [
            {
              type: 'paragraph',
              attrs: buildAttrsFromElement(child),
              content: collectInlineContent(child)
            }
          ]
        });
      } else {
        content.push({
          type: 'paragraph',
          attrs: buildAttrsFromElement(child),
          content: collectInlineContent(child)
        });
      }
    });

    return JSON.stringify({
      type: 'doc',
      attrs: currentPreferences,
      content: content
    });
  }

  function notifyHost() {
    if (suppressOutgoing || isComposing) return;
    if (window.InkVaultEditorBridge && window.InkVaultEditorBridge.onDocumentJsonChanged) {
      window.InkVaultEditorBridge.onDocumentJsonChanged(serializeDocument());
    }
  }

  editor.addEventListener('compositionstart', function () { isComposing = true; });
  editor.addEventListener('compositionend', function () {
    isComposing = false;
    notifyHost();
  });
  editor.addEventListener('input', notifyHost);

  window.InkVaultEditor = {
    setDocumentJson: setDocumentJson,
    applyTheme: applyTheme,
    execFormat: function (command, value) {
      document.execCommand(command, false, value || null);
      notifyHost();
    },
    getDocumentJson: serializeDocument
  };
})();
