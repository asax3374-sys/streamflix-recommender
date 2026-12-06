'use strict';

const state = { token: localStorage.getItem('streamflix_token') || '', user: null, movies: [], view: 'home', toastTimer: null, selectedRating: 0 };
const $ = (selector, root=document) => root.querySelector(selector);
const $$ = (selector, root=document) => Array.from(root.querySelectorAll(selector));

function escapeHtml(value) {
  return String(value == null ? '' : value).replace(/[&<>"']/g, ch => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[ch]));
}
function params(data) { return new URLSearchParams(data || {}).toString(); }
async function api(path, method='GET', data=null) {
  const headers = {};
  if (state.token) headers.Authorization = 'Bearer ' + state.token;
  let body;
  if (data) { headers['Content-Type'] = 'application/x-www-form-urlencoded;charset=UTF-8'; body = params(data); }
  const response = await fetch(path, {method, headers, body});
  let payload = {};
  try { payload = await response.json(); } catch (_) {}
  if (!response.ok) {
    if (response.status === 401 && path !== '/api/login') logout(false);
    throw new Error(payload.error || 'No se pudo completar la solicitud.');
  }
  return payload;
}
function toast(message) {
  const el = $('#toast'); el.textContent = message; el.classList.add('show');
  clearTimeout(state.toastTimer); state.toastTimer = setTimeout(() => el.classList.remove('show'), 3000);
}
function showLogin() { $('#loginView').classList.remove('hidden'); $('#appView').classList.add('hidden'); }
function showApp() { $('#loginView').classList.add('hidden'); $('#appView').classList.remove('hidden'); }
function setUser(user) {
  state.user = user;
  $('#userName').textContent = user.fullName;
  $('#userRole').textContent = user.role === 'ADMIN' ? 'Administrador' : 'Mi cuenta';
  $('#avatar').textContent = (user.fullName || 'U').trim().charAt(0).toUpperCase();
  $('#adminNav').classList.toggle('hidden', user.role !== 'ADMIN');
}
async function boot() {
  if (!state.token) { showLogin(); return; }
  try {
    const user = await api('/api/me'); setUser(user); showApp(); await navigate('home');
  } catch (e) { showLogin(); }
}
$('#loginForm').addEventListener('submit', async event => {
  event.preventDefault(); $('#loginError').textContent = '';
  const form = new FormData(event.currentTarget);
  try {
    const result = await api('/api/login', 'POST', {username: form.get('username'), password: form.get('password')});
    state.token = result.token; localStorage.setItem('streamflix_token', state.token);
    setUser(result.user); showApp(); await navigate('home');
  } catch (e) { $('#loginError').textContent = e.message; }
});
async function logout(callApi=true) {
  if (callApi && state.token) { try { await api('/api/logout','POST',{}); } catch (_) {} }
  state.token = ''; state.user = null; localStorage.removeItem('streamflix_token'); showLogin();
}
$('#logoutBtn').addEventListener('click', () => logout(true));

$('#mainNav').addEventListener('click', event => {
  const button = event.target.closest('[data-view]');
  if (button) navigate(button.dataset.view);
});
async function navigate(view) {
  if (view === 'admin' || view === 'model') {
    if (!state.user || state.user.role !== 'ADMIN') return toast('Esta sección requiere permisos de administrador.');
  }
  state.view = view;
  $$('.nav-link').forEach(b => b.classList.toggle('active', b.dataset.view === view));
  const titles = {home:'Inicio', recommendations:'Recomendaciones para ti', catalog:'Explorar catálogo', history:'Mi historial', admin:'Panel administrativo', model:'Modelo de Inteligencia Artificial'};
  $('#pageTitle').textContent = titles[view] || 'StreamFlix';
  $('#content').innerHTML = '<div class="loading"><span class="spinner"></span> Cargando información...</div>';
  try {
    if (view === 'home') await renderHome();
    else if (view === 'recommendations') await renderRecommendations();
    else if (view === 'catalog') await renderCatalog();
    else if (view === 'history') await renderHistory();
    else if (view === 'admin') await renderAdmin();
    else if (view === 'model') await renderModel();
  } catch (e) { $('#content').innerHTML = `<div class="empty-state"><strong>No se pudo cargar esta sección</strong>${escapeHtml(e.message)}</div>`; }
}

async function getMovies() { state.movies = await api('/api/movies'); return state.movies; }
function iconFor(genres) {
  const text = String(genres || '').toLowerCase();
  if (text.includes('animación') || text.includes('familia')) return '✿';
  if (text.includes('ciencia ficción')) return '◉';
  if (text.includes('misterio') || text.includes('suspenso')) return '◈';
  if (text.includes('acción')) return '⚡';
  if (text.includes('romance') || text.includes('musical')) return '♫';
  if (text.includes('comedia')) return '☼';
  return '✦';
}
function posterTileFor(movie) {
  const title = String(movie.title || '').toLowerCase();
  const genres = String(movie.genres || '').toLowerCase();
  if (title.includes('duna')) return 1;
  if (title.includes('chihiro')) return 2;
  if (title.includes('coco') || title.includes('toy story') || title.includes('soul')) return 5;
  if (title.includes('la la land')) return 6;
  if (title.includes('mad max') || title.includes('john wick') || title.includes('gladiador') || title.includes('spider-man')) return 4;
  if (title.includes('origen') || title.includes('interestelar') || title.includes('la llegada') || title.includes('mision rescate')) return 0;
  if (title.includes('el menu')) return 7;
  if (title.includes('parasitos') || title.includes('knives out') || title.includes('silencio')) return 3;
  if (title.includes('shrek') || title.includes('hotel budapest')) return 8;
  if (genres.includes('romance') || genres.includes('musical')) return 6;
  if (genres.includes('acción')) return 4;
  if (genres.includes('ciencia ficción')) return 0;
  if (genres.includes('misterio') || genres.includes('suspenso') || genres.includes('crimen')) return 3;
  if (genres.includes('animación') || genres.includes('familia') || genres.includes('fantasía')) return 2;
  if (genres.includes('comedia')) return 8;
  return 5;
}
function movieCard(movie, recommendation=false) {
  const score = recommendation && movie.score != null ? `<span class="score-pill">✦ ${Number(movie.score).toFixed(1)}% afinidad</span>` : '';
  const reason = recommendation && movie.reason ? `<div class="recommend-reason">${escapeHtml(movie.reason)}</div>` : '';
  const avg = Number(movie.averageRating) > 0 ? `★ ${Number(movie.averageRating).toFixed(1)}` : 'Nuevo';
  const artClass = 'poster-tile-' + posterTileFor(movie);
  return `<article class="movie-card">
    <div class="movie-art ${artClass}" data-open-movie="${escapeHtml(movie.id)}"><span class="art-year">${escapeHtml(movie.year)}</span><strong class="art-title">${escapeHtml(movie.title)}</strong></div>
    <div class="movie-info"><div class="movie-title-row"><h3>${escapeHtml(movie.title)}</h3><span class="movie-rating">${avg}</span></div>
    <div class="movie-meta">${escapeHtml(movie.genres)} · ${escapeHtml(movie.duration)} min</div>${reason}${score}
    <div class="movie-actions"><button class="btn btn-secondary btn-small" data-rate="${escapeHtml(movie.id)}">★ Calificar</button><button class="btn btn-quiet btn-small" data-watch="${escapeHtml(movie.id)}">Ver</button></div></div>
  </article>`;
}
function statCard(icon,label,value) { return `<div class="stat-card"><div class="stat-icon">${icon}</div><div><small>${escapeHtml(label)}</small><strong>${escapeHtml(value)}</strong></div></div>`; }
function heading(kicker,title,description,action='') { return `<div class="page-heading"><div><div class="section-label">${escapeHtml(kicker)}</div><h1>${escapeHtml(title)}</h1><p>${escapeHtml(description)}</p></div>${action}</div>`; }

async function renderHome() {
  const [recommendations, movies, dashboard] = await Promise.all([api('/api/recommendations?limit=8'), getMovies(), api('/api/dashboard')]);
  const featured = recommendations[0] || movies[0];
  const popular = [...movies].sort((a,b) => (b.averageRating || 0) - (a.averageRating || 0)).slice(0,4);
  $('#content').innerHTML = `${heading('TU ESPACIO PERSONAL','Hola, '+state.user.fullName.split(' ')[0]+' 👋','Descubre historias seleccionadas a partir de tus preferencias.')}
    <section class="hero hero-featured"><div class="hero-content"><div class="hero-kicker">✦ RECOMENDACIÓN DESTACADA PARA TI</div><h1>${escapeHtml(featured ? featured.title : 'Descubre tu próxima película')}</h1><p>${escapeHtml(featured ? (featured.description || 'Una historia que podría convertirse en una de tus favoritas.') : 'Califica algunas películas para personalizar tus recomendaciones.')}</p><button class="btn btn-primary" data-rate="${featured ? escapeHtml(featured.id) : ''}" ${featured?'':'disabled'}>Calificar película <span>→</span></button></div><div class="hero-side"><strong>${escapeHtml(featured ? featured.title : 'STREAMFLIX')}</strong><span>${escapeHtml(featured ? featured.genres : 'Cine para todos')}</span></div></section>
    <div class="stats-grid">${statCard('★','Películas calificadas',dashboard.ratedMovies)}${statCard('◷','Películas vistas',dashboard.watchedMovies)}${statCard('✦','Tu promedio',dashboard.averageRating ? dashboard.averageRating+'/5' : '—')}${statCard('▦','Títulos disponibles',movies.length)}</div>
    <div class="section-head"><h2>Recomendadas para ti</h2><button data-go="recommendations">Ver todas →</button></div><div class="movie-grid">${recommendations.slice(0,4).map(m=>movieCard(m,true)).join('') || '<div class="empty-state">Aún no hay recomendaciones.</div>'}</div>
    <div class="section-head"><h2>Favoritas de la comunidad</h2><button data-go="catalog">Explorar catálogo →</button></div><div class="movie-grid">${popular.map(m=>movieCard(m)).join('')}</div>`;
}
async function renderRecommendations() {
  const list = await api('/api/recommendations?limit=20');
  $('#content').innerHTML = `${heading('MOTOR DE RECOMENDACIÓN','Hechas para tus gustos','Combinamos patrones de usuarios similares, características de películas y clasificación ID3.')}
    <div class="notice">El porcentaje representa una puntuación interna del prototipo, no una probabilidad clínica ni una garantía de que te gustará. Las recomendaciones se actualizan cuando calificas o registras películas vistas.</div>
    <div class="movie-grid">${list.map(m=>movieCard(m,true)).join('') || '<div class="empty-state"><strong>Necesitamos conocerte un poco más</strong>Califica películas del catálogo para construir tu perfil de preferencias.</div>'}</div>`;
}
async function renderCatalog() {
  const movies = await getMovies();
  $('#content').innerHTML = `${heading('BIBLIOTECA STREAMFLIX','Explora el catálogo','Busca por título, género o descubre nuevas películas.')}
    <div class="toolbar"><input id="catalogSearch" class="search-input" placeholder="Buscar película o género..."><select id="genreFilter" class="filter-select"><option value="">Todos los géneros</option>${[...new Set(movies.flatMap(m=>m.genres.split(',').map(g=>g.trim())))].sort().map(g=>`<option>${escapeHtml(g)}</option>`).join('')}</select><span class="muted tiny" id="catalogCount">${movies.length} títulos</span></div><div id="catalogGrid" class="movie-grid">${movies.map(m=>movieCard(m)).join('')}</div>`;
  $('#catalogSearch').addEventListener('input', filterCatalog); $('#genreFilter').addEventListener('change', filterCatalog);
}
function filterCatalog() {
  const q=$('#catalogSearch').value.toLowerCase(), genre=$('#genreFilter').value.toLowerCase();
  const list=state.movies.filter(m=>(m.title+' '+m.genres+' '+m.description).toLowerCase().includes(q) && (!genre || m.genres.toLowerCase().includes(genre)));
  $('#catalogGrid').innerHTML=list.map(m=>movieCard(m)).join('') || '<div class="empty-state">No encontramos títulos con esos filtros.</div>';
  $('#catalogCount').textContent=list.length+' títulos';
}
async function renderHistory() {
  const history = await api('/api/history');
  $('#content').innerHTML = `${heading('TU ACTIVIDAD','Mi historial','Películas que registraste como vistas en StreamFlix.')}
    ${history.length ? `<div class="movie-grid">${history.map(m=>movieCard(m)).join('')}</div>` : '<div class="empty-state"><strong>Tu historial está vacío</strong>Cuando marques una película como vista aparecerá aquí.</div>'}`;
}

async function renderAdmin() {
  const [movies,users,stats] = await Promise.all([getMovies(),api('/api/admin/users'),api('/api/admin/stats')]);
  const movieRows=movies.map(m=>`<tr><td><strong>${escapeHtml(m.title)}</strong><br><span class="muted">${escapeHtml(m.id)}</span></td><td>${escapeHtml(m.genres)}</td><td>${m.year}</td><td>${m.averageRating?m.averageRating+'/5':'—'}</td><td><div class="table-actions"><button class="btn btn-secondary btn-small" data-edit-movie="${escapeHtml(m.id)}">Editar</button><button class="btn btn-danger btn-small" data-delete-movie="${escapeHtml(m.id)}">Borrar</button></div></td></tr>`).join('');
  const userRows=users.filter(u=>u.role!=='ADMIN').map(u=>`<tr><td>${escapeHtml(u.fullName)}</td><td>${escapeHtml(u.username)}</td><td>${escapeHtml(u.id)}</td><td><button class="btn btn-secondary btn-small" data-edit-user="${escapeHtml(u.id)}">Editar</button> <button class="btn btn-danger btn-small" data-delete-user="${escapeHtml(u.id)}">Borrar</button></td></tr>`).join('');
  $('#content').innerHTML = `${heading('CENTRO DE CONTROL','Panel administrativo','Gestiona el catálogo y los usuarios; consulta indicadores del prototipo.')}
    <div class="stats-grid">${statCard('♙','Usuarios registrados',stats.users)}${statCard('▦','Películas',stats.movies)}${statCard('★','Calificaciones',stats.ratings)}${statCard('◷','Visualizaciones',stats.views)}${statCard('★','Promedio global',stats.averageRating ? stats.averageRating+'/5' : '—')}</div>
    <div class="admin-grid"><section class="panel"><h3 id="movieFormTitle">＋ Registrar película</h3><form id="movieForm"><input type="hidden" name="id"><div class="form-grid"><div class="field full"><label>Título</label><input name="title" placeholder="Nombre de la película" required></div><div class="field full"><label>Géneros (separados por coma)</label><input name="genres" placeholder="Acción, Ciencia ficción" required></div><div class="field"><label>Año</label><input name="year" type="number" min="1888" max="2100" required></div><div class="field"><label>Duración (minutos)</label><input name="duration" type="number" min="1" max="600" required></div><div class="field full"><label>Sinopsis</label><textarea name="description" placeholder="Descripción breve"></textarea></div></div><div class="panel-actions"><button type="button" class="btn btn-quiet btn-small" id="clearMovieForm">Limpiar</button><button class="btn btn-primary btn-small" type="submit">Guardar película</button></div></form></section>
    <section class="panel"><h3>＋ Registrar usuario</h3><form id="userForm"><input type="hidden" name="id"><div class="field"><label>Nombre completo</label><input name="fullName" required></div><div class="field"><label>Nombre de usuario</label><input name="username" required></div><div class="field"><label>Contraseña (mínimo 6 caracteres)</label><input name="password" type="password" placeholder="Obligatoria al crear; opcional al editar"></div><div class="panel-actions"><button type="button" class="btn btn-quiet btn-small" id="clearUserForm">Limpiar</button><button class="btn btn-primary btn-small" type="submit">Guardar usuario</button></div></form></section></div>
    <section class="panel"><h3>Catálogo de películas</h3><div class="table-wrap"><table class="data-table"><thead><tr><th>TÍTULO</th><th>GÉNEROS</th><th>AÑO</th><th>VALORACIÓN</th><th>ACCIONES</th></tr></thead><tbody>${movieRows}</tbody></table></div></section>
    <section class="panel"><h3>Usuarios de la plataforma</h3><div class="table-wrap"><table class="data-table"><thead><tr><th>NOMBRE</th><th>USUARIO</th><th>ID</th><th>ACCIONES</th></tr></thead><tbody>${userRows || '<tr><td colspan="4">No hay usuarios.</td></tr>'}</tbody></table></div></section>`;
  $('#movieForm').addEventListener('submit', saveMovie); $('#userForm').addEventListener('submit', saveUser);
  $('#clearMovieForm').addEventListener('click', clearMovieForm); $('#clearUserForm').addEventListener('click', clearUserForm);
}
function clearMovieForm() { $('#movieForm').reset(); $('#movieForm [name=id]').value=''; $('#movieFormTitle').textContent='＋ Registrar película'; }
function clearUserForm() { $('#userForm').reset(); $('#userForm [name=id]').value=''; }
async function saveMovie(e) { e.preventDefault(); const data=Object.fromEntries(new FormData(e.currentTarget).entries()); try { await api('/api/admin/movies/save','POST',data); toast('Película guardada.'); await renderAdmin(); } catch(err) { toast(err.message); } }
async function saveUser(e) { e.preventDefault(); const data=Object.fromEntries(new FormData(e.currentTarget).entries()); try { await api('/api/admin/users/save','POST',data); toast('Usuario guardado.'); await renderAdmin(); } catch(err) { toast(err.message); } }

async function renderModel() {
  const data = await api('/api/insights');
  const accuracy=Number(data.crossValidationAccuracy || 0).toFixed(1);
  const ranking=data.rankingComparison || {};
  $('#content').innerHTML = `${heading('INTELIGENCIA ARTIFICIAL','Modelo de recomendación ID3','Inspecciona el clasificador que complementa el sistema híbrido.')}
    <div class="notice">${escapeHtml(data.validationNote || '')} La etiqueta LIKE se asigna a valoraciones de 4 o 5; DISLIKE a valoraciones de 1 a 3. El árbol aprende con género principal, época y duración.</div>
    <div class="model-grid"><div class="model-metric"><small>MUESTRAS DE ENTRENAMIENTO</small><strong>${data.trainingSamples}</strong></div><div class="model-metric"><small>ENTROPÍA DE LA RAÍZ</small><strong>${Number(data.rootEntropy).toFixed(4)}</strong></div><div class="model-metric"><small>GANANCIA DE LA RAÍZ</small><strong>${Number(data.rootInformationGain).toFixed(4)}</strong></div><div class="model-metric"><small>VALIDACIÓN CRUZADA (${data.crossValidationFolds} FOLDS)</small><strong>${accuracy}%</strong></div><div class="model-metric"><small>CLASE LIKE</small><strong>${data.positiveSamples}</strong></div><div class="model-metric"><small>CLASE DISLIKE</small><strong>${data.negativeSamples}</strong></div></div>
    <section class="panel" style="margin-top:18px"><h3>Comparación: ranking popular vs. sistema híbrido</h3><p class="muted tiny">Evaluación offline Top-${ranking.cutoff || 5} con valoraciones reservadas de usuarios del conjunto de demostración.</p><div class="model-grid"><div class="model-metric"><small>PRECISION@5 · POPULARIDAD</small><strong>${Number(ranking.baselinePrecisionAtK || 0).toFixed(1)}%</strong></div><div class="model-metric"><small>PRECISION@5 · HÍBRIDO</small><strong>${Number(ranking.hybridPrecisionAtK || 0).toFixed(1)}%</strong></div><div class="model-metric"><small>RECALL@5 · POPULARIDAD</small><strong>${Number(ranking.baselineRecallAtK || 0).toFixed(1)}%</strong></div><div class="model-metric"><small>RECALL@5 · HÍBRIDO</small><strong>${Number(ranking.hybridRecallAtK || 0).toFixed(1)}%</strong></div></div><p class="muted tiny">Usuarios evaluados: ${ranking.evaluatedUsers || 0} · Elementos positivos reservados: ${ranking.relevantHeldOutItems || 0}.</p><div class="notice">${escapeHtml(ranking.limitation || 'Resultados de demostración.')}</div></section>
    <section class="panel" style="margin-top:18px"><h3>Árbol de decisión generado</h3><p class="muted tiny">Atributo inicial seleccionado: <strong>${escapeHtml(data.rootAttribute)}</strong>. El árbol puede cambiar cuando se agregan o modifican calificaciones.</p><div id="treeVisual">${renderTree(data.tree,0)}</div></section>
    <section class="panel"><h3>¿Cómo se calcula la recomendación híbrida?</h3><div class="model-grid"><div class="model-metric"><small>FILTRADO COLABORATIVO</small><strong>50%</strong><p class="muted tiny">Correlación de Pearson entre usuarios similares.</p></div><div class="model-metric"><small>ANÁLISIS DE CONTENIDO</small><strong>30%</strong><p class="muted tiny">Afinidad con géneros de películas calificadas.</p></div><div class="model-metric"><small>CLASIFICADOR ID3</small><strong>20%</strong><p class="muted tiny">Probabilidad de clase positiva según rasgos del título.</p></div></div><p class="muted tiny">Cuando aún no hay suficiente historial colaborativo, el motor redistribuye el peso hacia contenido, popularidad e ID3.</p></section>`;
}
function renderTree(node,depth) {
  if(!node) return '';
  const branches=node.branches || {}; const leaf=node.attribute==='HOJA';
  let html=`<div class="tree-node" style="margin-left:${Math.min(depth*13,52)}px"><strong>${leaf?'Resultado: '+escapeHtml(node.prediction):'Dividir por: '+escapeHtml(node.attribute)}</strong><div class="tree-branch">Muestras: ${node.samples} · LIKE: ${node.likes} · DISLIKE: ${node.dislikes} · Entropía: ${Number(node.entropy).toFixed(3)}${!leaf?' · Ganancia: '+Number(node.informationGain).toFixed(3):''}</div>`;
  for(const [label,child] of Object.entries(branches)) html+=`<div class="tree-branch">↳ ${escapeHtml(label)}</div>${renderTree(child,depth+1)}`;
  return html+'</div>';
}

// Global click delegation for cards, navigation shortcuts and administration.
document.addEventListener('click', async event => {
  const go=event.target.closest('[data-go]'); if(go) return navigate(go.dataset.go);
  const rate=event.target.closest('[data-rate]'); if(rate && rate.dataset.rate) return openRate(rate.dataset.rate);
  const watch=event.target.closest('[data-watch]'); if(watch) { try { await api('/api/watch','POST',{movieId:watch.dataset.watch}); toast('Se agregó a tu historial.'); if(state.view==='history') await renderHistory(); else if(state.view==='home') await renderHome(); } catch(e) { toast(e.message); } return; }
  const open=event.target.closest('[data-open-movie]'); if(open) return openMovie(open.dataset.openMovie);
  const editMovie=event.target.closest('[data-edit-movie]'); if(editMovie) { const m=state.movies.find(x=>x.id===editMovie.dataset.editMovie); if(m) { const f=$('#movieForm'); f.elements.id.value=m.id; f.elements.title.value=m.title; f.elements.genres.value=m.genres; f.elements.year.value=m.year; f.elements.duration.value=m.duration; f.elements.description.value=m.description; $('#movieFormTitle').textContent='✎ Editar película'; f.scrollIntoView({behavior:'smooth',block:'center'}); } return; }
  const deleteMovie=event.target.closest('[data-delete-movie]'); if(deleteMovie && confirm('¿Eliminar esta película y sus valoraciones e historial asociado?')) { try { await api('/api/admin/movies/delete','POST',{id:deleteMovie.dataset.deleteMovie}); toast('Película eliminada.'); await renderAdmin(); } catch(e) { toast(e.message); } return; }
  const editUser=event.target.closest('[data-edit-user]'); if(editUser) { const users=await api('/api/admin/users'); const u=users.find(x=>x.id===editUser.dataset.editUser); if(u) { const f=$('#userForm'); f.elements.id.value=u.id; f.elements.fullName.value=u.fullName; f.elements.username.value=u.username; f.elements.password.value=''; f.scrollIntoView({behavior:'smooth',block:'center'}); } return; }
  const deleteUser=event.target.closest('[data-delete-user]'); if(deleteUser && confirm('¿Eliminar este usuario y sus valoraciones e historial?')) { try { await api('/api/admin/users/delete','POST',{id:deleteUser.dataset.deleteUser}); toast('Usuario eliminado.'); await renderAdmin(); } catch(e) { toast(e.message); } return; }
  if(event.target.closest('[data-close]')) closeModal();
});

function openRate(movieId) {
  const movie=state.movies.find(m=>m.id===movieId); if(!movie) return;
  state.selectedRating=0;
  $('#modalCard').innerHTML=`<div class="section-label">TU OPINIÓN CUENTA</div><h2>${escapeHtml(movie.title)}</h2><p>${escapeHtml(movie.genres)} · ${movie.year} · ${movie.duration} min</p><p>¿Cuánto te gustó esta película? Tu valoración ayuda a entrenar y personalizar las recomendaciones.</p><div class="stars" id="starPicker">${[1,2,3,4,5].map(n=>`<button class="star-btn" data-star="${n}" aria-label="${n} estrellas">★</button>`).join('')}</div><div class="modal-actions"><button class="btn btn-quiet" data-close="1">Cancelar</button><button class="btn btn-primary" id="saveRating" disabled>Guardar valoración</button></div>`;
  $('#modal').classList.remove('hidden'); $('#modal').setAttribute('aria-hidden','false');
}
function closeModal() { $('#modal').classList.add('hidden'); $('#modal').setAttribute('aria-hidden','true'); }
$('#modal').addEventListener('click', event => {
  const star=event.target.closest('[data-star]');
  if(star) { state.selectedRating=Number(star.dataset.star); $$('.star-btn').forEach(b=>b.classList.toggle('selected',Number(b.dataset.star)<=state.selectedRating)); $('#saveRating').disabled=false; }
});
$('#modal').addEventListener('click', async event => {
  if(event.target.id==='saveRating') {
    const title=$('#modalCard h2').textContent; const movie=state.movies.find(m=>m.title===title); if(!movie || !state.selectedRating) return;
    try { await api('/api/ratings','POST',{movieId:movie.id,rating:state.selectedRating}); closeModal(); toast('Valoración guardada. Recalculando recomendaciones...'); if(state.view==='home') await renderHome(); else if(state.view==='recommendations') await renderRecommendations(); else if(state.view==='catalog') await renderCatalog(); else if(state.view==='admin') await renderAdmin(); }
    catch(e) { toast(e.message); }
  }
});
async function openMovie(movieId) {
  if(!state.movies.length) await getMovies(); const m=state.movies.find(x=>x.id===movieId); if(!m) return;
  $('#modalCard').innerHTML=`<div class="section-label">DETALLE DE PELÍCULA</div><h2>${escapeHtml(m.title)}</h2><p>${escapeHtml(m.genres)} · ${m.year} · ${m.duration} minutos</p><p>${escapeHtml(m.description)}</p><div class="modal-actions"><button class="btn btn-quiet" data-close="1">Cerrar</button><button class="btn btn-secondary" data-watch="${escapeHtml(m.id)}">Marcar como vista</button><button class="btn btn-primary" data-rate="${escapeHtml(m.id)}">★ Calificar</button></div>`;
  $('#modal').classList.remove('hidden'); $('#modal').setAttribute('aria-hidden','false');
}

boot();
