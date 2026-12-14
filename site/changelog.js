(() => {
  const lang = document.body.dataset.language === 'en' ? 'en' : 'zh';
  const copy = lang === 'en'
    ? { loading: 'Loading release notes…', failed: 'Release notes could not be loaded.', empty: 'No published release notes yet.', retry: 'Try again', latest: 'LATEST', releases: n => `${n} releases`, version: v => `Version ${v}`, date: 'Published', index: 'Version index', standard: 'APK', sha: 'SHA-256', previous: 'Previous', next: 'Next', page: (n, total) => `Page ${n} of ${total}` }
    : { loading: '正在加载版本记录…', failed: '暂时无法加载版本记录。', empty: '还没有已发布的版本记录。', retry: '重试', latest: '最新版本', releases: n => `${n} 个版本`, version: v => `版本 ${v}`, date: '发布时间', index: '版本索引', standard: 'APK', sha: 'SHA-256 校验值', previous: '上一页', next: '下一页', page: (n, total) => `第 ${n} / ${total} 页` };
  const list = document.getElementById('release-list');
  const count = document.getElementById('release-count');
  const indexList = document.getElementById('version-index-list');
  const pagination = document.getElementById('pagination');
  const pageSize = 5;
  let allReleases = [];
  let page = 0;
  let activeIndex = 0;

  function state(message, retry) {
    const box = document.createElement('div');
    box.className = 'state-card';
    const text = document.createElement('p');
    text.textContent = message;
    box.append(text);
    if (retry) {
      const link = document.createElement('a');
      link.href = '#';
      link.textContent = copy.retry;
      link.addEventListener('click', event => { event.preventDefault(); load(); });
      box.append(link);
    }
    list.replaceChildren(box);
  }

  function makeNotes(items, language) {
    if (!Array.isArray(items) || items.length === 0) return null;
    const section = document.createElement('section');
    section.className = `note-language ${language}`;
    const heading = document.createElement('h3');
    heading.textContent = language === 'zh' ? '中文' : 'English';
    const ul = document.createElement('ul');
    for (const item of items) {
      const li = document.createElement('li');
      li.textContent = String(item);
      ul.append(li);
    }
    section.append(heading, ul);
    return section;
  }

  function makeDownloads(release) {
    const tag = `v${String(release.v || '').replace(/^v/i, '')}`;
    const downloads = document.createElement('div');
    downloads.className = 'release-downloads';
    for (const [name, label] of [['castbay-tv.apk', copy.standard]]) {
      const url = `/releases/${encodeURIComponent(tag)}/${name}`;
      const download = document.createElement('a');
      download.href = url;
      download.textContent = label;
      download.setAttribute('download', '');
      const checksum = document.createElement('a');
      checksum.href = `${url}.sha256`;
      checksum.textContent = copy.sha;
      checksum.setAttribute('aria-label', `${copy.sha}: ${label}`);
      downloads.append(download, checksum);
    }
    return downloads;
  }

  function renderIndex() {
    const fragment = document.createDocumentFragment();
    allReleases.forEach((release, index) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.textContent = copy.version(String(release.v || '—'));
      if (index === activeIndex) button.setAttribute('aria-current', 'location');
      button.addEventListener('click', () => {
        activeIndex = index;
        page = Math.floor(index / pageSize);
        renderPage();
        document.getElementById(`release-${index}`)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
      fragment.append(button);
    });
    indexList.replaceChildren(fragment);
  }

  function renderPagination(totalPages) {
    pagination.hidden = totalPages <= 1;
    if (pagination.hidden) return;
    const previous = document.createElement('button');
    previous.type = 'button';
    previous.textContent = copy.previous;
    previous.disabled = page === 0;
    previous.addEventListener('click', () => { page--; activeIndex = page * pageSize; renderPage(); });
    const status = document.createElement('span');
    status.className = 'page-status';
    status.textContent = copy.page(page + 1, totalPages);
    const next = document.createElement('button');
    next.type = 'button';
    next.textContent = copy.next;
    next.disabled = page + 1 >= totalPages;
    next.addEventListener('click', () => { page++; activeIndex = page * pageSize; renderPage(); });
    pagination.replaceChildren(previous, status, next);
  }

  function renderPage() {
    const totalPages = Math.ceil(allReleases.length / pageSize);
    const start = page * pageSize;
    const visibleReleases = allReleases.slice(start, start + pageSize);
    const fragment = document.createDocumentFragment();
    visibleReleases.forEach((release, offset) => {
      const index = start + offset;
      const article = document.createElement('article');
      article.id = `release-${index}`;
      article.className = `release-card${index === 0 ? ' latest' : ''}`;

      const heading = document.createElement('div');
      heading.className = 'release-head';
      const version = document.createElement('h3');
      version.className = 'release-version';
      version.textContent = copy.version(String(release.v || '—'));
      heading.append(version);
      if (index === 0) {
        const badge = document.createElement('span');
        badge.className = 'latest-badge';
        badge.textContent = copy.latest;
        heading.append(badge);
      }
      if (release.date && /^\d{4}-\d{2}-\d{2}$/.test(release.date)) {
        const date = document.createElement('time');
        date.className = 'release-date';
        date.dateTime = release.date;
        date.textContent = `${copy.date} · ${release.date}`;
        heading.append(date);
      }

      const notes = document.createElement('div');
      notes.className = 'release-notes';
      const preferred = lang === 'zh' ? 'zh' : 'en';
      const fallback = preferred === 'zh' ? 'en' : 'zh';
      const chosen = makeNotes(release[preferred], preferred) || makeNotes(release[fallback], fallback);
      if (chosen) notes.append(chosen);
      article.append(heading, notes, makeDownloads(release));
      fragment.append(article);
    });
    list.replaceChildren(fragment);
    renderIndex();
    renderPagination(totalPages);
  }

  function render(releases) {
    if (!Array.isArray(releases) || releases.length === 0) {
      count.hidden = true;
      state(copy.empty, false);
      return;
    }
    allReleases = releases;
    page = 0;
    activeIndex = 0;
    count.textContent = copy.releases(releases.length);
    count.hidden = false;
    renderPage();
  }

  async function load() {
    state(copy.loading, false);
    try {
      let response = await fetch('/download/notes.json', { cache: 'no-store', headers: { Accept: 'application/json' } });
      if (!response.ok) {
        response = await fetch('/changelog-notes.json', { cache: 'no-store', headers: { Accept: 'application/json' } });
      }
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const data = await response.json();
      render(data.releases);
    } catch (_) {
      state(copy.failed, true);
    }
  }

  load();
})();
