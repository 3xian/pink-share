(function () {
  'use strict';

  var $ = function (id) { return document.getElementById(id); };

  var ICONS = {
    image: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="16" rx="4"/><circle cx="8.5" cy="9.5" r="1.6"/><path d="m4 18 5-5.5 4 4.2 2.6-2.6L20 19"/></svg>',
    video: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="5" width="19" height="14" rx="4"/><path d="m10 9 5 3-5 3z" fill="currentColor"/></svg>',
    audio: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V6l10-2v12"/><circle cx="6.5" cy="18" r="2.5"/><circle cx="16.5" cy="16" r="2.5"/></svg>',
    doc: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M14 3H7a3 3 0 0 0-3 3v12a3 3 0 0 0 3 3h10a3 3 0 0 0 3-3V9z"/><path d="M14 3v6h6M8 13h8M8 17h5"/></svg>',
    archive: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="3" y="4" width="18" height="5" rx="2"/><path d="M5 9v9a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V9M10 13h4"/></svg>',
    other: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M14 3H7a3 3 0 0 0-3 3v12a3 3 0 0 0 3 3h10a3 3 0 0 0 3-3V9z"/><path d="M14 3v6h6"/></svg>',
    download: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v12m0 0-4.5-4.5M12 16l4.5-4.5M5 20h14"/></svg>',
    link: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1.2 1.2"/><path d="M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1.2-1.2"/></svg>'
  };

  var LABELS = { image: '图片', video: '视频', audio: '音频', doc: '文档', archive: '压缩包', other: '其它' };
  var TINTS = { image: '#111111', video: '#2b2b2e', audio: '#55555a', doc: '#7c7c82', archive: '#55555a', other: '#7c7c82' };

  var state = {
    files: [],
    device: '',
    visitors: 0,
    allowUpload: true,
    filter: 'all',
    query: '',
    seen: {},
    firstLoad: true,
    lastSignature: '',
    offline: false
  };

  function store(key, value) {
    try {
      if (value === undefined) return window.localStorage.getItem(key);
      window.localStorage.setItem(key, value);
    } catch (e) { /* private mode */ }
    return null;
  }

  var nick = store('pinkshare_nick');
  if (!nick) {
    nick = '访客' + Math.random().toString(36).slice(2, 6).toUpperCase();
    store('pinkshare_nick', nick);
  }

  function escapeHtml(text) {
    return String(text).replace(/[&<>"']/g, function (c) {
      return { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c];
    });
  }

  function humanSize(bytes) {
    if (bytes < 0) return '未知大小';
    if (bytes < 1024) return bytes + ' B';
    var units = ['KB', 'MB', 'GB', 'TB'];
    var value = bytes / 1024;
    var index = 0;
    while (value >= 1024 && index < units.length - 1) { value /= 1024; index++; }
    return (value >= 100 ? value.toFixed(0) : value.toFixed(1)) + ' ' + units[index];
  }

  function categoryOf(file) {
    var mime = (file.mime || '').toLowerCase();
    var name = (file.name || '').toLowerCase();
    if (mime.indexOf('image/') === 0) return 'image';
    if (mime.indexOf('video/') === 0) return 'video';
    if (mime.indexOf('audio/') === 0) return 'audio';
    if (mime === 'application/pdf' || /\.pdf$/.test(name)) return 'doc';
    if (/zip|compressed|tar|rar/.test(mime) || /\.(zip|rar|7z|gz|tar|apk)$/.test(name)) return 'archive';
    if (mime.indexOf('text/') === 0 || /word|sheet|presentation/.test(mime) || /\.(md|json|csv|yml|yaml|xml|log|txt)$/.test(name)) return 'doc';
    return 'other';
  }

  function toast(message, isError) {
    var el = document.createElement('div');
    el.className = 'toast' + (isError ? ' err' : '');
    el.textContent = message;
    $('toasts').appendChild(el);
    setTimeout(function () {
      el.classList.add('out');
      setTimeout(function () { el.remove(); }, 320);
    }, 2400);
  }

  function bump(el) {
    el.classList.remove('bump');
    void el.offsetWidth;
    el.classList.add('bump');
  }

  function setStat(id, value) {
    var el = $(id);
    if (el.textContent !== String(value)) {
      el.textContent = value;
      bump(el);
    }
  }

  function copyText(text) {
    var done = function () { toast('链接已复制'); };
    var fallback = function () {
      var area = document.createElement('textarea');
      area.value = text;
      area.setAttribute('readonly', '');
      area.style.position = 'fixed';
      area.style.opacity = '0';
      document.body.appendChild(area);
      area.select();
      try {
        document.execCommand('copy');
        done();
      } catch (e) {
        toast('复制失败，请手动长按链接', true);
      }
      area.remove();
    };
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(done, fallback);
    } else {
      fallback();
    }
  }

  function visibleFiles() {
    var query = state.query.trim().toLowerCase();
    return state.files.filter(function (file) {
      if (state.filter !== 'all' && categoryOf(file) !== state.filter) return false;
      if (query && file.name.toLowerCase().indexOf(query) === -1) return false;
      return true;
    });
  }

  function buildChips() {
    var present = {};
    state.files.forEach(function (file) { present[categoryOf(file)] = (present[categoryOf(file)] || 0) + 1; });
    var order = ['image', 'video', 'audio', 'doc', 'archive', 'other'];
    var html = '<button class="chip' + (state.filter === 'all' ? ' active' : '') + '" data-cat="all">全部 ' + state.files.length + '</button>';
    order.forEach(function (cat) {
      if (!present[cat]) return;
      html += '<button class="chip' + (state.filter === cat ? ' active' : '') + '" data-cat="' + cat + '">' + LABELS[cat] + ' ' + present[cat] + '</button>';
    });
    $('chips').innerHTML = html;
  }

  function cardHtml(file, index) {
    var cat = categoryOf(file);
    var isImage = cat === 'image';
    var thumb = isImage
      ? '<img src="' + file.url + '?inline=1" alt="" loading="lazy">'
      : ICONS[cat];
    var fresh = !state.firstLoad && !state.seen[file.id];
    return '<article class="card' + (fresh ? ' fresh' : '') + '" data-id="' + file.id + '" style="--d:' + Math.min(index * 35, 350) + 'ms;--tint:' + TINTS[cat] + '">' +
      '<div class="card-head">' +
        '<div class="thumb">' + thumb + '</div>' +
        '<div class="card-title">' +
          '<h3 class="card-name" title="' + escapeHtml(file.name) + '">' + escapeHtml(file.name) + '</h3>' +
          '<p class="card-meta"><span>' + humanSize(file.size) + '</span><span class="tag">' + escapeHtml(file.uploader || '访客') + '</span></p>' +
        '</div>' +
      '</div>' +
      '<div class="card-foot">' +
        '<span class="count" data-count>' + ICONS.download + '<b>' + file.downloads + '</b></span>' +
        '<button class="btn icon" data-act="copy" title="复制下载链接">' + ICONS.link + '</button>' +
        '<a class="btn primary" href="' + file.url + '" download="' + escapeHtml(file.name) + '"><span class="btn-dot">' + ICONS.download + '</span>下载</a>' +
      '</div>' +
    '</article>';
  }

  function render() {
    var files = visibleFiles();
    var signature = files.map(function (f) { return f.id; }).join(',');
    if (signature !== state.lastSignature) {
      state.lastSignature = signature;
      $('grid').innerHTML = files.map(cardHtml).join('');
      files.forEach(function (f) { state.seen[f.id] = true; });
    } else {
      files.forEach(function (file) {
        var card = $('grid').querySelector('[data-id="' + file.id + '"]');
        if (!card) return;
        var counter = card.querySelector('[data-count] b');
        if (counter && counter.textContent !== String(file.downloads)) {
          counter.textContent = file.downloads;
          bump(counter);
        }
      });
    }
    $('empty').hidden = files.length > 0;
    $('empty').querySelector('h2').textContent = state.files.length === 0 ? '还没有文件' : '没有匹配的文件';
    $('empty').querySelector('p').textContent = state.files.length === 0
      ? '在上面上传第一个文件吧，同一局域网的任何人都可以直接下载。'
      : '换个筛选条件或搜索词试试。';
    $('skeleton').hidden = true;
    $('skeleton').style.display = 'none';
    buildChips();
  }

  function applyState(data) {
    state.files = data.files || [];
    state.device = data.device || 'PinkShare';
    state.visitors = data.visitors || 0;
    state.allowUpload = data.allowUpload !== false;
    $('deviceName').textContent = state.device + ' 的分享';
    setStat('statFiles', state.files.length);
    setStat('statSize', humanSize(state.files.reduce(function (sum, f) { return sum + Math.max(f.size, 0); }, 0)));
    setStat('statVisitors', state.visitors);
    $('uploadSection').classList.toggle('disabled', !state.allowUpload);
    render();
    state.firstLoad = false;
  }

  function pulse() {
    var dot = $('pulseDot');
    dot.classList.add('on');
    setTimeout(function () { dot.classList.remove('on'); }, 220);
  }

  function refresh() {
    return fetch('/api/state', { cache: 'no-store' })
      .then(function (res) {
        if (!res.ok) throw new Error('bad status');
        return res.json();
      })
      .then(function (data) {
        state.offline = false;
        applyState(data);
        pulse();
      })
      .catch(function () {
        if (!state.offline) {
          state.offline = true;
          toast('连接断开，正在重试…', true);
        }
      });
  }

  var queue = [];
  var active = 0;

  function pump() {
    while (active < 3 && queue.length) {
      var job = queue.shift();
      active++;
      job(function () {
        active--;
        pump();
      });
    }
  }

  function enqueue(file) {
    var row = document.createElement('div');
    row.className = 'q-item';
    row.innerHTML = '<div class="thumb" style="--tint:#111111">' + ICONS.other + '</div>' +
      '<div><div class="q-name"></div><div class="bar"><i></i></div>' +
      '<div class="q-meta"><span class="q-state">等待中</span><span class="q-size"></span></div></div>' +
      '<button class="btn ghost" data-act="cancel">取消</button>';
    row.querySelector('.q-name').textContent = file.name;
    row.querySelector('.q-size').textContent = humanSize(file.size);
    $('queue').appendChild(row);

    var bar = row.querySelector('.bar > i');
    var status = row.querySelector('.q-state');
    var cancelled = false;
    var xhr = null;

    row.querySelector('[data-act="cancel"]').addEventListener('click', function () {
      cancelled = true;
      if (xhr) xhr.abort();
      row.classList.add('leaving');
      setTimeout(function () { row.remove(); }, 300);
    });

    var finish = function (ok, message) {
      row.classList.add(ok ? 'done' : 'fail');
      status.textContent = message;
      bar.style.width = '100%';
      setTimeout(function () {
        row.classList.add('leaving');
        setTimeout(function () { row.remove(); }, 320);
      }, ok ? 900 : 2600);
      if (ok) refresh();
    };

    queue.push(function (done) {
      if (cancelled) { done(); return; }
      var form = new FormData();
      form.append('uploader', nick);
      form.append('files', file, file.name);
      xhr = new XMLHttpRequest();
      xhr.open('POST', '/upload');
      xhr.upload.onprogress = function (event) {
        if (!event.lengthComputable) return;
        var ratio = event.loaded / event.total;
        bar.style.width = (ratio * 100).toFixed(1) + '%';
        status.textContent = ratio >= 1 ? '处理中…' : Math.round(ratio * 100) + '%';
      };
      xhr.onload = function () {
        if (xhr.status === 200) finish(true, '完成');
        else finish(false, xhr.status === 413 ? '文件过大' : xhr.status === 507 ? '存储空间不足' : '上传失败');
        done();
      };
      xhr.onerror = function () { finish(false, '网络中断'); done(); };
      xhr.onabort = function () { done(); };
      status.textContent = '上传中';
      xhr.send(form);
    });
    pump();
  }

  function bind() {
    $('meName').textContent = nick;
    $('meChip').addEventListener('click', function () {
      var value = window.prompt('你的昵称（会显示在上传的文件上）', nick);
      if (value && value.trim()) {
        nick = value.trim().slice(0, 24);
        store('pinkshare_nick', nick);
        $('meName').textContent = nick;
        toast('昵称已更新');
      }
    });

    var input = $('fileInput');
    var zone = $('dropzone');
    input.addEventListener('change', function () {
      Array.prototype.forEach.call(input.files, enqueue);
      input.value = '';
    });

    ['dragenter', 'dragover'].forEach(function (type) {
      zone.addEventListener(type, function (event) {
        event.preventDefault();
        zone.classList.add('drag');
      });
    });
    ['dragleave', 'drop'].forEach(function (type) {
      zone.addEventListener(type, function (event) {
        event.preventDefault();
        zone.classList.remove('drag');
      });
    });
    zone.addEventListener('drop', function (event) {
      if (event.dataTransfer && event.dataTransfer.files) {
        Array.prototype.forEach.call(event.dataTransfer.files, enqueue);
      }
    });

    $('search').addEventListener('input', function (event) {
      state.query = event.target.value;
      render();
    });

    $('chips').addEventListener('click', function (event) {
      var chip = event.target.closest('.chip');
      if (!chip) return;
      state.filter = chip.dataset.cat;
      render();
    });

    $('grid').addEventListener('click', function (event) {
      var card = event.target.closest('.card');
      if (!card) return;
      var id = card.dataset.id;
      var copy = event.target.closest('[data-act="copy"]');
      if (copy) {
        copyText(window.location.origin + '/d/' + id);
        return;
      }
      if (event.target.tagName === 'IMG') {
        openLightbox(id);
      }
    });

    $('lightboxClose').addEventListener('click', closeLightbox);
    $('lightbox').addEventListener('click', function (event) {
      if (event.target === $('lightbox')) closeLightbox();
    });
    document.addEventListener('keydown', function (event) {
      if (event.key === 'Escape') closeLightbox();
    });

    document.addEventListener('click', function (event) {
      var btn = event.target.closest('.btn');
      if (!btn) return;
      var rect = btn.getBoundingClientRect();
      btn.style.setProperty('--x', (event.clientX - rect.left) + 'px');
      btn.style.setProperty('--y', (event.clientY - rect.top) + 'px');
    });
  }

  function openLightbox(id) {
    var file = state.files.filter(function (f) { return f.id === id; })[0];
    if (!file) return;
    $('lightboxImg').src = file.url + '?inline=1';
    $('lightboxName').textContent = file.name;
    $('lightboxDownload').href = file.url;
    $('lightboxDownload').setAttribute('download', file.name);
    $('lightbox').hidden = false;
  }

  function closeLightbox() {
    $('lightbox').hidden = true;
    $('lightboxImg').removeAttribute('src');
  }

  bind();
  refresh();
  setInterval(refresh, 3000);
})();
