/* ============================================================
   青囊智答 · 鲸鱼娘 Live2D 助手
   模型素材：DS鲸鱼娘（上善无形 / ZipZipPipe / 氵六青）
   模型许可：CC BY-NC-SA 4.0（非商业使用，保留署名）
   运行库：PIXI.js + pixi-live2d-display + Live2D Cubism Core
   ============================================================ */
(function () {
  'use strict';

  const BASE = './live2d';
  const canvas = document.getElementById('whaleCanvas');
  const stage = document.getElementById('whaleStage');
  const bubble = document.getElementById('whaleBubble');
  const statusBtn = document.getElementById('whaleStatus');
  const statusText = document.getElementById('whaleStatusText');
  const muteBtn = document.getElementById('whaleMute');
  const loading = document.getElementById('whaleLoading');
  const root = document.getElementById('whaleCompanion');
  if (!canvas || !stage || !root) return;

  const state = {
    app: null,
    model: null,
    core: null,
    ready: false,
    speaking: false,
    paused: false,
    autoSpeak: true,
    lastText: '',
    speechToken: 0,
    bubbleTimer: 0,
    pointer: { x: 0, y: 0, at: 0, seen: false },
    gaze: { x: 0, y: 0, tx: 0, ty: 0, driftX: 0, driftY: 0, nextDrift: 0 },
    nextAction: 0,
    actionTimer: 0,
    talkPhase: 0,
    lastFrame: 0,
    ttsBase: (window.HLK_TTS_BASE || 'http://127.0.0.1:3002'),
    ttsVoice: 'zh-CN-XiaoyiNeural',
    audio: null,
    audioUrl: '',
    ttsAbort: null,
    clickCount: 0,
    clickHistory: [],
    fx: { active: false, type: '', start: 0, duration: 0, base: null }
  };

  const LINES = {
    hello: '我是鲸鱼娘，点我互动一下～',
    ready: '知识库我熟，问吧！',
    thinking: '让我翻翻资料……',
    answer: '答案来啦，我读给你听～',
    noAnswer: '先问我一个问题吧，鱼片～',
    muted: '自动播报关掉啦，点小喇叭还能听。',
    unmuted: '自动播报打开，回答完我就读给你听～',
    stopped: '好，先不读了。',
    error: '模型没加载出来，检查一下 3000 端口～'
  };

  const ACTIONS = [
    { group: 'bubble', line: '吹个泡泡，答案就浮出来啦～' },
    { group: 'splash', line: '喷水！凉快一下再答题～' },
    { group: 'openLid', line: '打开小盒子，看看里面有什么～' }
  ];

  // 点击鲸鱼娘时的短句库：动作、台词都随机，最近说过的不会立刻重复
  const CLICK_REACTIONS = [
    { text: '鱼片，我在呢～今天想先聊血压、血糖，还是心脏？', fx: 'jump', group: 'bubble', fxMs: 1400 },
    { text: '别急，我先站起来伸个懒腰，再慢慢和你说。', fx: 'stand', group: 'aidale', fxMs: 1500 },
    { text: '原地小跑一圈，回来继续帮你翻资料～', fx: 'run', group: 'splash', fxMs: 1600 },
    { text: '转个圈给你看！晕乎乎也要把答案找出来。', fx: 'spin', group: 'aidale', fxMs: 1250 },
    { text: '你这一下戳到我的鳍啦，不过……再来一下也可以。', fx: 'pose', group: 'openLid', fxMs: 1400 },
    { text: '刚翻完资料，脑袋里还冒着泡泡呢。', fx: 'jump', group: 'bubble', fxMs: 1350 },
    { text: '要听我读重点吗？点下面的小喇叭，我就念给你听。', fx: 'pose', group: 'selfieQuick', fxMs: 1300 },
    { text: '跑完这一圈，我就继续答题，别追我呀～', fx: 'run', group: 'splash', fxMs: 1650 },
    { text: '我站好啦，你问吧，我认真听着。', fx: 'stand', group: 'aidale', fxMs: 1500 },
    { text: '你再点我，我就要表演连续转圈啦。', fx: 'spin', group: 'aidale', fxMs: 1200 },
    { text: '你问的问题，我都记在小本本上啦。', fx: 'pose', group: 'openLid', fxMs: 1350 },
    { text: '今天的知识点，想从高血压还是糖尿病开始？', fx: 'jump', group: 'bubble', fxMs: 1400 },
    { text: '要是没听清刚才那段，我可以再读一遍，慢慢来。', fx: 'pose', group: 'aidale', fxMs: 1350 },
    { text: '我跑得快，但翻资料不能急，等我一下下。', fx: 'run', group: 'splash', fxMs: 1600 },
    { text: '尾巴都翘起来了，这个问题交给我吧。', fx: 'jump', group: 'bubble', fxMs: 1350 },
    { text: '鱼片，别老坐着，起来活动一下，我也陪你站一会儿。', fx: 'stand', group: 'aidale', fxMs: 1550 },
    { text: '低血糖、头晕这些信号，可别忽略哦。', fx: 'pose', group: 'openLid', fxMs: 1350 },
    { text: '你点我这么多次，是不是在偷偷检查我有没有偷懒？', fx: 'spin', group: 'aidale', fxMs: 1250 },
    { text: '我在这儿呢，随时可以问知识库里的问题。', fx: 'pose', group: 'selfieQuick', fxMs: 1300 },
    { text: '再点一下，我就表演一个原地小跑～', fx: 'run', group: 'splash', fxMs: 1600 }
  ];

  function timeWord() {
    const h = new Date().getHours();
    if (h < 5) return '这么晚还没睡';
    if (h < 11) return '早上好';
    if (h < 14) return '中午好';
    if (h < 18) return '下午好';
    return '晚上好';
  }

  function chooseClickReaction() {
    const pool = [];
    if (state.lastText) {
      pool.push({ text: '刚才那段听清楚了吗？没听清我可以再读一遍。', fx: 'pose', group: 'selfieQuick', fxMs: 1300 });
    } else {
      pool.push({ text: '先问我一个知识库问题吧，鱼片～我马上翻资料。', fx: 'jump', group: 'bubble', fxMs: 1400 });
    }
    if (!state.autoSpeak) {
      pool.push({ text: '自动播报关着，但你想听的话，我可以单独说给你听。', fx: 'stand', group: 'aidale', fxMs: 1500 });
    }
    if (state.clickCount >= 3) {
      pool.push({ text: '你已经点我第 ' + (state.clickCount + 1) + ' 次啦，是不是想多聊一会儿？', fx: 'spin', group: 'aidale', fxMs: 1250 });
    }
    pool.push({ text: timeWord() + '，鱼片～想复习哪一块？', fx: 'jump', group: 'bubble', fxMs: 1400 });
    pool.push.apply(pool, CLICK_REACTIONS);

    const unseen = pool.filter(function (item) {
      return state.clickHistory.indexOf(item.text) === -1;
    });
    const list = unseen.length ? unseen : pool;
    const pick = list[Math.floor(Math.random() * list.length)];
    state.clickHistory.push(pick.text);
    if (state.clickHistory.length > 6) state.clickHistory.shift();
    return pick;
  }

  function clamp(v, a, b) { return Math.max(a, Math.min(b, v)); }

  function showBubble(text, ms) {
    if (!bubble || !text) return;
    bubble.textContent = text;
    bubble.classList.add('show');
    clearTimeout(state.bubbleTimer);
    state.bubbleTimer = setTimeout(function () {
      bubble.classList.remove('show');
    }, ms || 2800);
  }

  function setSpeakingUI(on, label, paused) {
    state.speaking = !!on;
    state.paused = !!on && !!paused;
    root.classList.toggle('speaking', !!on && !state.paused);
    root.classList.toggle('paused', state.paused);
    if (statusText) statusText.textContent = on ? (label || '语音播报中') : '鲸鱼娘在线';
    const btn = document.getElementById('btnSpeak');
    if (btn) btn.classList.toggle('on', !!on);
    if (statusBtn) {
      statusBtn.setAttribute('aria-label',
        !on ? '重播上一段回答' : state.paused ? '继续语音播报' : '暂停语音播报');
    }
  }

  function syncMuteUI() {
    if (!muteBtn) return;
    muteBtn.classList.toggle('off', !state.autoSpeak);
    muteBtn.title = state.autoSpeak ? '自动语音播报：开' : '自动语音播报：关';
    muteBtn.setAttribute('aria-label', state.autoSpeak ? '关闭自动语音播报' : '打开自动语音播报');
  }

  function cleanText(text) {
    return String(text || '')
      .replace(/```[\s\S]*?```/g, ' ')
      .replace(/\[\d+\]/g, '')
      .replace(/[*#>`]/g, '')
      .replace(/\s+/g, ' ')
      .replace(/。/g, '。')
      .trim();
  }

  function pickVoice() {
    if (!('speechSynthesis' in window)) return null;
    const voices = speechSynthesis.getVoices() || [];
    const zh = voices.filter(function (v) { return /^zh(-|_)?/i.test(v.lang || '') || /Chinese|中文|国语|普通话/i.test(v.name || ''); });
    const preferred = ['Xiaoyi', 'Xiaoxiao', 'Natural', 'Yaoyao', 'Tingting', 'Meijia', 'Huihui'];
    for (let i = 0; i < preferred.length; i++) {
      const found = zh.find(function (v) { return new RegExp(preferred[i], 'i').test(v.name || ''); });
      if (found) return found;
    }
    return zh[0] || null;
  }

  function cleanupAudio() {
    if (state.ttsAbort) {
      try { state.ttsAbort.abort(); } catch (e) {}
      state.ttsAbort = null;
    }
    if (state.audio) {
      try {
        state.audio.onended = null;
        state.audio.onerror = null;
        state.audio.pause();
        state.audio.removeAttribute('src');
        state.audio.load();
      } catch (e) {}
      state.audio = null;
    }
    if (state.audioUrl) {
      try { URL.revokeObjectURL(state.audioUrl); } catch (e) {}
      state.audioUrl = '';
    }
  }

  function finishSpeech(token) {
    if (token !== state.speechToken) return;
    cleanupAudio();
    setSpeakingUI(false);
  }

  function pauseSpeaking() {
    if (state.audio && !state.audio.ended) {
      try { state.audio.pause(); } catch (e) {}
      setSpeakingUI(true, '语音已暂停', true);
      showBubble('先暂停一下，点我再继续～', 1800);
      return true;
    }
    if ('speechSynthesis' in window && (speechSynthesis.speaking || speechSynthesis.pending)) {
      try { speechSynthesis.pause(); } catch (e) {}
      setSpeakingUI(true, '语音已暂停', true);
      showBubble('先暂停一下，点我再继续～', 1800);
      return true;
    }
    return false;
  }

  function resumeSpeaking() {
    if (state.audio && state.audio.paused && !state.audio.ended) {
      setSpeakingUI(true, '语音播报中');
      state.audio.play().catch(function () {
        showBubble('继续播放失败，再点一下试试～', 2000);
      });
      return true;
    }
    if ('speechSynthesis' in window && speechSynthesis.paused) {
      setSpeakingUI(true, '语音播报中');
      try { speechSynthesis.resume(); } catch (e) {}
      return true;
    }
    return false;
  }

  // 浏览器对超长语音的支持不一致，按句切成短段排队，避免读十几秒后突然中断
  function splitSpeech(text) {
    const parts = String(text || '').match(/[^。！？；!?;]+[。！？；!?;]?/g) || [String(text || '')];
    const chunks = [];
    let buf = '';
    for (let i = 0; i < parts.length; i++) {
      const s = parts[i];
      if (buf && (buf + s).length > 120) {
        chunks.push(buf);
        buf = s;
      } else {
        buf += s;
      }
    }
    if (buf.trim()) chunks.push(buf);
    return chunks.filter(function (s) { return s.trim(); });
  }

  function speakBrowser(content, token, opts) {
    if (!('speechSynthesis' in window)) {
      finishSpeech(token);
      return false;
    }
    const voice = pickVoice();
    const chunks = splitSpeech(content);
    let index = 0;

    function nextChunk() {
      if (token !== state.speechToken) return;
      if (index >= chunks.length) { finishSpeech(token); return; }
      const u = new SpeechSynthesisUtterance(chunks[index]);
      if (voice) u.voice = voice;
      u.lang = 'zh-CN';
      u.rate = 1.02;
      u.pitch = 1.08;
      u.volume = 1;
      u.onstart = function () {
        if (token !== state.speechToken) return;
        setSpeakingUI(true, '语音播报中');
        if (opts.auto && index === 0) showBubble(LINES.answer, 3000);
      };
      u.onend = function () {
        if (token !== state.speechToken) return;
        index++;
        nextChunk();
      };
      u.onerror = function () {
        if (token !== state.speechToken) return;
        finishSpeech(token);
      };
      try { speechSynthesis.speak(u); } catch (e) { finishSpeech(token); }
    }

    setSpeakingUI(true, '语音播报中');
    try {
      nextChunk();
      setTimeout(function () {
        if (token !== state.speechToken) return;
        if (!speechSynthesis.speaking && !speechSynthesis.pending) finishSpeech(token);
      }, 900);
      return true;
    } catch (e) {
      finishSpeech(token);
      showBubble('语音播报启动失败，请点一下页面再试～');
      return false;
    }
  }

  function speak(text, opts) {
    opts = opts || {};
    if (opts.auto && !state.autoSpeak) return false;

    let content = cleanText(text);
    if (!content) return false;
    // 统一 RAG 的回答可能更长；自动朗读完整内容，不再固定截断前 560 字。
    // 如果用户想只听重点，仍可手动暂停或关闭自动播报。

    const token = ++state.speechToken;
    cleanupAudio();
    try { speechSynthesis.cancel(); } catch (e) {}
    if (!opts.keepMotion) resetMotion();
    setSpeakingUI(true, '语音准备中…');

    // 1) 优先使用本地 3002 的 Edge 神经语音（小伊）
    // 2) 服务没开 / 网络失败 / 浏览器拦截自动播放时，回退浏览器自带中文语音
    const controller = new AbortController();
    state.ttsAbort = controller;
    const ttsTimeout = setTimeout(function () {
      try { controller.abort(); } catch (e) {}
    }, 15000);
    const fallback = function () {
      if (token !== state.speechToken) return;
      clearTimeout(ttsTimeout);
      state.ttsAbort = null;
      state.audio = null;
      return speakBrowser(content, token, opts);
    };

    fetch(state.ttsBase + '/tts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text: content, voice: state.ttsVoice }),
      signal: controller.signal
    }).then(function (res) {
      if (!res.ok) throw new Error('TTS HTTP ' + res.status);
      return res.blob();
    }).then(function (blob) {
      if (token !== state.speechToken) return;
      clearTimeout(ttsTimeout);
      state.ttsAbort = null;
      const url = URL.createObjectURL(blob);
      state.audioUrl = url;
      const audio = new Audio(url);
      state.audio = audio;
      audio.onplay = function () {
        if (token !== state.speechToken) return;
        setSpeakingUI(true, '语音播报中');
        if (opts.auto) showBubble(LINES.answer, 3000);
      };
      audio.onended = function () { finishSpeech(token); };
      audio.onerror = function () {
        if (token !== state.speechToken) return;
        cleanupAudio();
        if (!speakBrowser(content, token, opts)) finishSpeech(token);
      };
      audio.play().catch(function () {
        if (token !== state.speechToken) return;
        cleanupAudio();
        if (!speakBrowser(content, token, opts)) {
          finishSpeech(token);
          showBubble('点一下页面或小喇叭再试一次～', 2600);
        }
      });
    }).catch(function (err) {
      if (token !== state.speechToken) return;
      if (err && err.name === 'AbortError') { fallback(); return; }
      console.warn('[WhalePet] online TTS unavailable, fallback to browser voice:', err);
      fallback();
    });

    return true;
  }

  function stopSpeaking(silent) {
    state.speechToken++;
    cleanupAudio();
    try { speechSynthesis.cancel(); } catch (e) {}
    setSpeakingUI(false);
    state.nextAction = performance.now() + 9000;
    if (!silent) showBubble(LINES.stopped, 1800);
  }

  function toggleSpeak(text) {
    if (state.speaking) {
      if (state.paused) return resumeSpeaking();
      if (pauseSpeaking()) return true;
      // 还在等待 TTS 音频时没有可暂停的对象，按停止处理
      stopSpeaking();
      return false;
    }
    const content = cleanText(text || state.lastText);
    if (!content) { showBubble(LINES.noAnswer, 2600); return false; }
    const ok = speak(content, { auto: false });
    if (ok) showBubble('开始朗读啦，点下面按钮可以暂停～', 2200);
    return ok;
  }

  function playAction(force) {
    if (!state.ready || !state.model || state.speaking) return;
    const now = performance.now();
    if (!force && now < state.nextAction) return;
    state.nextAction = now + 24000 + Math.random() * 22000;
    const item = ACTIONS[Math.floor(Math.random() * ACTIONS.length)];
    try {
      state.model.motion(item.group, 0, 3);
      showBubble(item.line, 2500);
      // 有些动作会带出道具并停留很久；几秒后收回待机，避免一直顶着锤子/杯子
      clearTimeout(state.actionTimer);
      state.actionTimer = setTimeout(resetMotion, 4200);
    } catch (e) {
      // 某些动作组不存在时静默回退到待机，不影响页面
      console.warn('whale motion failed:', item.group, e);
    }
  }

  function userReact() {
    if (!state.ready || !state.model) return false;
    // 正在读答案时点她，不打断长回答；暂停态则继续读
    if (state.speaking) {
      if (state.paused) {
        resumeSpeaking();
        showBubble('好，继续读给你听～', 1600);
      } else {
        showBubble('我先把这段读完，再陪你玩～', 1600);
      }
      return false;
    }

    const reaction = chooseClickReaction();
    state.clickCount += 1;
    state.nextAction = performance.now() + 28000 + Math.random() * 18000;
    clearTimeout(state.actionTimer);

    startFx(reaction.fx, reaction.fxMs);
    try {
      const p = state.model.motion(reaction.group, 0, 3);
      if (p && typeof p.catch === 'function') p.catch(function () {});
    } catch (e) {
      console.warn('whale click motion failed:', reaction.group, e);
    }
    state.actionTimer = setTimeout(resetMotion, 4600);

    showBubble(reaction.text, 3600);
    // 点击事件本身是用户手势，直接调用 TTS，避免浏览器把自动播放拦掉
    speak(reaction.text, { auto: false, keepMotion: true });
    return true;
  }

  function resetMotion() {
    if (!state.model) return;
    cancelFx();
    try { state.model.internalModel.motionManager.stopAllMotions(); } catch (e) {}
    try { state.model.motion('idle', 0, 1); } catch (e) {}
  }

  function cancelFx() {
    if (!state.model) return;
    if (state.fx.active && state.fx.base) {
      const m = state.model;
      m.x = state.fx.base.x;
      m.y = state.fx.base.y;
      m.scale.set(state.fx.base.scale, state.fx.base.scale);
      m.rotation = state.fx.base.rotation;
    }
    state.fx.active = false;
    state.fx.type = '';
    if (stage) {
      stage.classList.remove('fx-jump', 'fx-run', 'fx-spin', 'fx-stand', 'fx-pose');
    }
  }

  function startFx(type, duration) {
    if (!state.model) return;
    cancelFx();
    const m = state.model;
    state.fx.active = true;
    state.fx.type = type || 'pose';
    state.fx.start = performance.now();
    state.fx.duration = duration || 1400;
    state.fx.base = {
      x: m.x,
      y: m.y,
      scale: m.scale.x,
      rotation: m.rotation
    };
    if (stage) {
      stage.classList.remove('fx-jump', 'fx-run', 'fx-spin', 'fx-stand', 'fx-pose');
      stage.classList.add('fx-' + state.fx.type);
    }
  }

  // 这个模型本身只有坐姿/道具动作，没有独立腿部骨骼；
  // 用容器级的位移、缩放和旋转，配合原有动作，做出跳、跑、转圈、起身的“大动作”观感。
  function updateFx(now) {
    const fx = state.fx;
    if (!fx.active || !state.model || !fx.base) return;
    const m = state.model;
    const t = clamp((now - fx.start) / Math.max(1, fx.duration), 0, 1);
    const wave = Math.sin(Math.PI * t);
    const stageH = stage ? Math.max(1, stage.clientHeight) : 380;
    const stageW = stage ? Math.max(1, stage.clientWidth) : 320;
    let x = fx.base.x;
    let y = fx.base.y;
    let scale = fx.base.scale;
    let rotation = fx.base.rotation;

    if (fx.type === 'jump') {
      const lift = wave;
      y -= lift * Math.min(46, stageH * 0.13);
      scale *= 1 + 0.07 * lift;
      rotation += 0.045 * Math.sin(Math.PI * 2 * t);
    } else if (fx.type === 'run') {
      const span = Math.min(28, stageW * 0.085);
      x += Math.sin(t * Math.PI * 2) * span;
      y -= Math.abs(Math.sin(t * Math.PI * 4)) * Math.min(12, stageH * 0.04);
      scale *= 1 - 0.08 * wave;
      rotation += Math.sin(t * Math.PI * 4) * 0.028;
    } else if (fx.type === 'spin') {
      rotation += t * Math.PI * 2;
      scale *= 1 - 0.12 * wave;
      y -= wave * Math.min(14, stageH * 0.04);
    } else if (fx.type === 'stand') {
      y -= wave * Math.min(34, stageH * 0.10);
      scale *= 1 + 0.07 * wave;
      rotation += Math.sin(t * Math.PI * 2) * 0.018;
    } else {
      // pose：轻轻踮脚、放大一点，重心保持稳定
      y -= wave * Math.min(18, stageH * 0.05);
      scale *= 1 + 0.045 * wave;
      rotation += Math.sin(t * Math.PI * 2) * 0.035;
    }

    m.x = x;
    m.y = y;
    m.scale.set(scale, scale);
    m.rotation = rotation;

    if (t >= 1) {
      cancelFx();
    }
  }

  function layoutModel() {
    if (!state.app || !state.model) return;
    cancelFx();
    const w = Math.max(1, stage.clientWidth);
    const h = Math.max(1, stage.clientHeight);
    state.app.renderer.resize(w, h);
    const im = state.model.internalModel;
    const baseW = im.originalWidth || im.width || 1;
    const baseH = im.originalHeight || im.height || 1;
    const scale = Math.min(w / baseW, h / baseH) * 0.98;
    state.model.scale.set(scale);
    state.model.anchor.set(0.5, 0.5);
    state.model.x = w / 2;
    state.model.y = h / 2;
  }

  function updateGaze(now) {
    if (!state.model || !state.ready) return;
    const fc = state.model.internalModel.focusController;
    if (!fc) return;
    let wantX = 0, wantY = 0;
    const fresh = state.pointer.seen && now - state.pointer.at < 2200;
    if (fresh) {
      const r = stage.getBoundingClientRect();
      const dx = state.pointer.x - (r.left + r.width / 2);
      const dy = state.pointer.y - (r.top + r.height / 2);
      wantX = clamp(dx / Math.max(r.width, window.innerWidth * 0.5), -1, 1) * 0.9;
      wantY = clamp(-dy / Math.max(r.height, window.innerHeight * 0.5), -1, 1) * 0.8;
    } else {
      if (now > state.gaze.nextDrift) {
        state.gaze.nextDrift = now + 1200 + Math.random() * 1800;
        state.gaze.driftX = (Math.random() * 2 - 1) * 0.12;
        state.gaze.driftY = (Math.random() * 2 - 1) * 0.08;
      }
      const t = now / 1000;
      wantX = state.gaze.driftX * 0.9 + Math.sin(t * 0.35) * 0.04;
      wantY = state.gaze.driftY * 0.9 + Math.cos(t * 0.28) * 0.03;
    }
    const dt = Math.min(0.1, (now - (state.lastFrame || now)) / 1000);
    state.lastFrame = now;
    const ease = clamp(dt * 3.2, 0, 1);
    state.gaze.x += (wantX - state.gaze.x) * ease;
    state.gaze.y += (wantY - state.gaze.y) * ease;
    try {
      fc.targetX = state.gaze.x;
      fc.targetY = state.gaze.y;
      fc.x = state.gaze.x;
      fc.y = state.gaze.y;
    } catch (e) {}
  }

  function tick() {
    if (!state.ready) return;
    const now = performance.now();
    updateFx(now);
    updateGaze(now);
    if (!state.speaking && now > state.nextAction) playAction(false);
  }

  async function loadScript(src) {
    return new Promise(function (resolve, reject) {
      const s = document.createElement('script');
      s.src = src;
      s.onload = resolve;
      s.onerror = reject;
      document.head.appendChild(s);
    });
  }

  async function init() {
    if (!('PIXI' in window)) await loadScript(BASE + '/vendor/pixi.min.js').catch(function () {});
    if (!('Live2DCubismCore' in window)) await loadScript(BASE + '/vendor/live2dcubismcore.min.js').catch(function () {});
    if (!window.PIXI || !window.PIXI.live2d) await loadScript(BASE + '/vendor/cubism4.min.js').catch(function () {});
    if (!window.PIXI || !window.PIXI.live2d) throw new Error('Live2D 运行库未就绪');

    const { Live2DModel } = PIXI.live2d;
    Live2DModel.registerTicker(PIXI.Ticker);
    const app = new PIXI.Application({
      view: canvas,
      width: stage.clientWidth || 320,
      height: stage.clientHeight || 380,
      backgroundAlpha: 0,
      antialias: true,
      autoDensity: true,
      resolution: Math.min(window.devicePixelRatio || 1, 1.5),
      powerPreference: 'low-power'
    });
    app.ticker.maxFPS = 30;
    state.app = app;

    const model = await Live2DModel.from(BASE + '/model/c_0120.model3.json', {
      autoInteract: false,
      autoUpdate: true,
      idleMotionGroup: 'idle'
    });
    state.model = model;
    state.core = model.internalModel.coreModel;
    model.eventMode = 'none';
    app.stage.addChild(model);
    layoutModel();

    // 口型：每帧在模型更新前写入，跟随朗读节奏张合
    model.internalModel.on('beforeModelUpdate', function () {
      if (!state.speaking || !state.core) return;
      state.talkPhase += 0.033;
      const open = 0.3 + 0.18 * Math.abs(Math.sin(state.talkPhase * 9.5));
      try { state.core.setParameterValueById('ParamMouthOpenY', open); } catch (e) {}
    });

    state.ready = true;
    if (loading) loading.classList.add('hide');
    root.classList.add('ready');
    setSpeakingUI(false);
    syncMuteUI();
    showBubble(LINES.hello, 3600);
    state.nextAction = performance.now() + 24000 + Math.random() * 20000;
    app.ticker.add(tick);

    window.addEventListener('resize', layoutModel);
    if (window.ResizeObserver) {
      new ResizeObserver(layoutModel).observe(stage);
    }
    document.addEventListener('visibilitychange', function () {
      if (document.hidden) app.ticker.stop();
      else app.ticker.start();
    });

    // 页面刚加载时先打个招呼，动作不抢开场
    setTimeout(function () { playAction(true); }, 3200);
    console.info('[WhalePet] Live2D ready, original size:', Math.round(model.internalModel.originalWidth), Math.round(model.internalModel.originalHeight));
  }

  // 指针位置给视线跟随用（页面任何位置都能看到她看向你）
  window.addEventListener('pointermove', function (e) {
    state.pointer.x = e.clientX;
    state.pointer.y = e.clientY;
    state.pointer.at = performance.now();
    state.pointer.seen = true;
  }, { passive: true });
  document.addEventListener('pointerleave', function () { state.pointer.seen = false; });

  stage.addEventListener('pointerdown', function (e) {
    if (e.target.closest && e.target.closest('.whale-mute')) return;
    if (!state.ready) return;
    userReact();
  });

  if (statusBtn) {
    statusBtn.addEventListener('click', function () {
      if (state.speaking) {
        toggleSpeak(state.lastText);
        return;
      }
      if (state.lastText) toggleSpeak(state.lastText);
      else showBubble(LINES.noAnswer, 2400);
    });
  }

  if (muteBtn) {
    muteBtn.addEventListener('click', function (e) {
      e.stopPropagation();
      state.autoSpeak = !state.autoSpeak;
      syncMuteUI();
      showBubble(state.autoSpeak ? LINES.unmuted : LINES.muted, 2600);
    });
  }

  // 暴露给主页面：回答完成后播报、按钮重播/停止
  window.WhalePet = {
    speak: function (text, opts) { return speak(text, opts); },
    stop: function (silent) { stopSpeaking(silent); },
    toggle: toggleSpeak,
    react: function () { return userReact(); },
    setThinking: function (text) { showBubble(text || LINES.thinking, 4200); },
    onAnswer: function (text) {
      state.lastText = text || '';
      if (state.autoSpeak) {
        showBubble('答案来啦，我读给你听～', 3200);
        setTimeout(function () { speak(text, { auto: true }); }, 500);
      } else {
        showBubble('答案来啦，点小喇叭听我读～', 3200);
      }
    },
    isReady: function () { return state.ready; },
    isSpeaking: function () { return state.speaking; },
    setLastText: function (text) { state.lastText = text || ''; },
    setAutoSpeak: function (on) { state.autoSpeak = !!on; syncMuteUI(); },
    setVoice: function (voice) {
      if (!voice) return state.ttsVoice;
      state.ttsVoice = String(voice);
      showBubble('音色已切换：' + state.ttsVoice.replace('zh-CN-', '').replace('Neural', ''), 2200);
      return state.ttsVoice;
    },
    getVoice: function () { return state.ttsVoice; }
  };

  init().catch(function (err) {
    console.error('[WhalePet] init failed:', err);
    state.ready = false;
    if (loading) {
      loading.classList.remove('hide');
      loading.innerHTML = '<span class="whale-error-dot"></span>' + LINES.error;
    }
    showBubble(LINES.error, 5000);
  });
})();
