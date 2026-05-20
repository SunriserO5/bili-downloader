<script>
const storageKey = 'bili_downloader_sessdata'

export default {
  data() {
    return {
      sessdata: localStorage.getItem(storageKey) || '',
      url: '',
      auth: null,
      parsed: null,
      streams: null,
      selectedItemId: null,
      selectedVideoId: '',
      selectedAudioId: '',
      selectedDirectId: '',
      qn: 80,
      busy: false,
      message: '',
      error: '',
      downloadPhase: '',
      downloadReceived: 0,
      downloadTotal: 0,
      downloadJobId: '',
      downloadProgressTimer: null,
      downloadStartedAt: 0,
      downloadLastAt: 0,
      downloadLastReceived: 0,
      downloadSpeed: 0,
      downloadEta: 0,
      downloadAbortController: null,
      downloadCancelled: false
    }
  },
  computed: {
    selectedItem() {
      return this.parsed?.items?.find(item => item.itemId === this.selectedItemId) || null
    },
    selectedVideo() {
      return this.streams?.videoStreams?.find(stream => stream.id === this.selectedVideoId) || null
    },
    selectedAudio() {
      return this.streams?.audioStreams?.find(stream => stream.id === this.selectedAudioId) || null
    },
    selectedDirect() {
      return this.streams?.directStreams?.find(stream => stream.id === this.selectedDirectId) || null
    },
    canDownload() {
      if (!this.streams) return false
      if (this.streams.requiresMerge) return Boolean(this.selectedVideo && this.selectedAudio)
      return Boolean(this.selectedDirect || this.selectedVideo)
    },
    downloadPercent() {
      if (!this.downloadTotal) return 0
      return Math.min(100, Math.round((this.downloadReceived / this.downloadTotal) * 100))
    },
    downloadProgressText() {
      const details = []
      if (!this.downloadTotal) {
        if (this.downloadReceived) details.push(this.formatBytes(this.downloadReceived))
      } else {
        details.push(`${this.downloadPercent}%`)
        details.push(`${this.formatBytes(this.downloadReceived)} / ${this.formatBytes(this.downloadTotal)}`)
      }
      if (this.downloadSpeed) details.push(`${this.formatBytes(this.downloadSpeed)}/s`)
      if (this.downloadEta) details.push(`剩余 ${this.formatDuration(this.downloadEta)}`)
      return details.length ? details.join(' · ') : '准备中'
    },
    isDownloading() {
      return this.busy && this.downloadJobId && !this.downloadCancelled
    }
  },
  watch: {
    sessdata(value) {
      localStorage.setItem(storageKey, value)
    }
  },
  methods: {
    clearCookie() {
      this.sessdata = ''
      this.auth = null
      localStorage.removeItem(storageKey)
    },
    async api(path, body) {
      const response = await fetch(path, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body)
      })
      const contentType = response.headers.get('content-type') || ''
      if (!response.ok) {
        const payload = contentType.includes('application/json') ? await response.json() : { error: await response.text() }
        throw new Error(payload.error || `请求失败：${response.status}`)
      }
      return response.json()
    },
    async checkAuth() {
      await this.run(async () => {
        this.auth = await this.api('/api/auth/check', { sessdata: this.sessdata })
        this.message = this.auth.login ? `已识别账号：${this.auth.uname}` : 'Cookie 可用，但当前未登录'
      })
    },
    async parseVideo() {
      await this.run(async () => {
        this.parsed = await this.api('/api/videos/parse', { url: this.url, sessdata: this.sessdata })
        this.streams = null
        this.selectedItemId = this.parsed.defaultItemId
        this.message = `已解析：${this.parsed.title}`
      })
    },
    async loadStreams() {
      if (!this.selectedItem) return
      await this.run(async () => {
        const item = this.selectedItem
        this.streams = await this.api('/api/videos/streams', {
          url: this.url,
          sessdata: this.sessdata,
          itemId: item.itemId,
          cid: item.cid,
          aid: item.aid,
          bvid: item.bvid,
          epId: item.epId,
          qn: Number(this.qn),
          fnval: 4048
        })
        this.selectedVideoId = this.streams.videoStreams?.[0]?.id || ''
        this.selectedAudioId = this.streams.audioStreams?.[0]?.id || ''
        this.selectedDirectId = this.streams.directStreams?.[0]?.id || ''
        this.message = '已获取可用流'
      })
    },
    async download() {
      const video = this.streams.requiresMerge ? this.selectedVideo : (this.selectedDirect || this.selectedVideo)
      const audio = this.streams.requiresMerge ? this.selectedAudio : null
      if (!video) return

      await this.run(async () => {
        this.resetDownloadProgress()
        const jobId = this.makeJobId()
        const controller = new AbortController()
        this.downloadJobId = jobId
        this.downloadAbortController = controller
        this.startBackendProgressPolling(jobId)
        this.downloadPhase = this.streams.requiresMerge ? '后端正在下载并合并音视频' : '正在连接视频流'
        try {
          const response = await fetch('/api/download', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              sessdata: this.sessdata,
              filename: this.filenameForDownload(),
              videoUrl: video.url,
              audioUrl: audio?.url || '',
              jobId
            }),
            signal: controller.signal
          })
          if (!response.ok) {
            const contentType = response.headers.get('content-type') || ''
            const payload = contentType.includes('application/json') ? await response.json() : { error: await response.text() }
            throw new Error(payload.error || `下载失败：${response.status}`)
          }
          this.stopBackendProgressPolling()
          const name = this.filenameFromDisposition(response.headers.get('content-disposition')) || 'download.mp4'
          this.setDownloadProgress(0, Number(response.headers.get('content-length')) || 0)
          this.downloadPhase = '浏览器正在接收 MP4'
          const blob = await this.blobWithProgress(response)
          const objectUrl = URL.createObjectURL(blob)
          const link = document.createElement('a')
          link.href = objectUrl
          link.download = name
          link.click()
          URL.revokeObjectURL(objectUrl)
          this.downloadPhase = '文件已交给浏览器保存'
          this.message = '下载完成'
        } catch (error) {
          if (this.downloadCancelled || error.name === 'AbortError') {
            this.downloadPhase = '已取消'
            this.message = '下载已取消'
            return
          }
          throw error
        } finally {
          this.stopBackendProgressPolling()
          this.downloadAbortController = null
        }
      })
    },
    async cancelDownload() {
      this.downloadCancelled = true
      this.downloadPhase = '正在取消'
      if (this.downloadAbortController) {
        this.downloadAbortController.abort()
      }
      if (this.downloadJobId) {
        try {
          await fetch(`/api/download/cancel/${encodeURIComponent(this.downloadJobId)}`, {
            method: 'POST'
          })
        } catch {
          // The local fetch abort is enough for the browser; backend cancel is best effort.
        }
      }
    },
    makeJobId() {
      if (crypto.randomUUID) return crypto.randomUUID()
      return `${Date.now()}-${Math.random().toString(16).slice(2)}`
    },
    startBackendProgressPolling(jobId) {
      this.stopBackendProgressPolling()
      const poll = async () => {
        try {
          const response = await fetch(`/api/download/progress/${encodeURIComponent(jobId)}`, {
            cache: 'no-store'
          })
          if (!response.ok) return
          const progress = await response.json()
          if (!progress.stage) return
          this.downloadPhase = progress.stage
          this.setDownloadProgress(progress.received || 0, progress.total || 0)
          if (progress.canceled) {
            this.downloadCancelled = true
            this.downloadPhase = '已取消'
            this.stopBackendProgressPolling()
          }
        } catch {
          // Progress is auxiliary; the download request itself reports hard failures.
        }
      }
      poll()
      this.downloadProgressTimer = window.setInterval(poll, 400)
    },
    stopBackendProgressPolling() {
      if (this.downloadProgressTimer) {
        window.clearInterval(this.downloadProgressTimer)
        this.downloadProgressTimer = null
      }
    },
    async blobWithProgress(response) {
      if (!response.body) {
        const blob = await response.blob()
        this.setDownloadProgress(blob.size, blob.size)
        return blob
      }

      const reader = response.body.getReader()
      const chunks = []
      while (true) {
        const { done, value } = await reader.read()
        if (done) break
        chunks.push(value)
        this.setDownloadProgress(this.downloadReceived + value.length, this.downloadTotal)
      }
      return new Blob(chunks, {
        type: response.headers.get('content-type') || 'application/octet-stream'
      })
    },
    setDownloadProgress(received, total) {
      const now = Date.now()
      if (!this.downloadStartedAt || received < this.downloadLastReceived) {
        this.downloadStartedAt = now
        this.downloadLastAt = now
        this.downloadLastReceived = received
        this.downloadSpeed = 0
      } else {
        const elapsed = (now - this.downloadLastAt) / 1000
        const delta = received - this.downloadLastReceived
        if (elapsed >= 0.25 && delta >= 0) {
          const instantSpeed = delta / elapsed
          this.downloadSpeed = this.downloadSpeed ? this.downloadSpeed * 0.7 + instantSpeed * 0.3 : instantSpeed
          this.downloadLastAt = now
          this.downloadLastReceived = received
        }
      }
      this.downloadReceived = received
      this.downloadTotal = total
      this.downloadEta = this.downloadSpeed && total > received ? (total - received) / this.downloadSpeed : 0
    },
    resetDownloadProgress() {
      this.downloadPhase = ''
      this.downloadReceived = 0
      this.downloadTotal = 0
      this.downloadJobId = ''
      this.downloadStartedAt = 0
      this.downloadLastAt = 0
      this.downloadLastReceived = 0
      this.downloadSpeed = 0
      this.downloadEta = 0
      this.downloadCancelled = false
      this.downloadAbortController = null
      this.stopBackendProgressPolling()
    },
    formatBytes(bytes) {
      if (!bytes) return '0 B'
      const units = ['B', 'KB', 'MB', 'GB']
      const index = Math.min(Math.floor(Math.log(bytes) / Math.log(1024)), units.length - 1)
      const value = bytes / 1024 ** index
      return `${value >= 10 || index === 0 ? value.toFixed(0) : value.toFixed(1)} ${units[index]}`
    },
    formatDuration(seconds) {
      const safe = Math.max(0, Math.round(seconds))
      const minutes = Math.floor(safe / 60)
      const rest = safe % 60
      if (minutes <= 0) return `${rest}s`
      return `${minutes}m ${rest}s`
    },
    filenameForDownload() {
      const series = this.parsed?.title || 'bili-video'
      const item = this.selectedItem
      if (!item) return `${series}.mp4`
      const prefix = this.parsed?.type === 'PGC'
        ? `E${String(item.index || 1).padStart(2, '0')}`
        : `P${String(item.index || 1).padStart(2, '0')}`
      return `${series}-${prefix}-${item.title || 'part'}.mp4`
    },
    videoStreamLabel(stream) {
      const quality = this.qualityLabel(stream)
      const codec = this.codecFriendly(stream.codecs)
      const frameRate = String(stream.frameRate || '').includes('60') ? '60 帧' : ''
      return [quality, codec, frameRate].filter(Boolean).join(' · ')
    },
    audioStreamLabel(stream) {
      const label = stream.label?.startsWith('音频') ? '默认音质' : `音质 ${stream.label}`
      return [label, stream.bandwidth ? `约 ${this.formatBytes(stream.bandwidth / 8)}/s` : ''].filter(Boolean).join(' · ')
    },
    directStreamLabel(stream) {
      const size = stream.size ? ` · ${this.formatBytes(stream.size)}` : ''
      return `${this.qualityLabel(stream)} · 单文件${size}`
    },
    qualityLabel(stream) {
      if (stream.height) return `${stream.height}P`
      const labels = {
        127: '8K',
        120: '4K',
        116: '1080P 60 帧',
        112: '1080P 高码率',
        80: '1080P',
        64: '720P',
        32: '480P',
        16: '360P'
      }
      return labels[stream.quality] || `${stream.quality || ''}P`
    },
    codecFriendly(codecs = '') {
      const value = codecs.toLowerCase()
      if (value.includes('av01')) return '新编码，体积最小'
      if (value.includes('hev') || value.includes('hvc')) return '体积较小'
      if (value.includes('avc')) return '兼容性最好'
      return '默认编码'
    },
    coverSrc(url) {
      if (!url) return ''
      return `/api/images/proxy?url=${encodeURIComponent(url)}`
    },
    filenameFromDisposition(header) {
      if (!header) return ''
      const encodedMatch = header.match(/filename\*=([^;]+)/i)
      if (encodedMatch) {
        const value = encodedMatch[1].trim().replace(/^"|"$/g, '')
        const encodedName = value.replace(/^UTF-8''/i, '')
        try {
          return decodeURIComponent(encodedName)
        } catch {
          return encodedName
        }
      }

      const fallbackMatch = header.match(/filename="([^"]+)"/i)
      const fallback = fallbackMatch?.[1] || ''
      return fallback.startsWith('=?') ? '' : fallback
    },
    async run(task) {
      this.busy = true
      this.error = ''
      this.message = ''
      try {
        await task()
      } catch (error) {
        this.error = error.message || '操作失败'
      } finally {
        this.busy = false
        this.stopBackendProgressPolling()
        if (this.error) {
          this.downloadPhase = ''
        }
      }
    }
  }
}
</script>

<template>
  <main class="shell">
    <section class="topbar">
      <div>
        <p class="eyebrow">Bili Downloader</p>
        <h1>视频解析下载工作台</h1>
      </div>
      <button class="ghost" @click="clearCookie">清除 Cookie</button>
    </section>

    <section class="panel">
      <label>SESSDATA</label>
      <p class="hint">为了获取更清晰的画质和访问权限，建议输入完整 Cookie</p>
      <textarea v-model.trim="sessdata" rows="3" placeholder="输入完整 Cookie 或仅 SESSDATA 值"></textarea>
      <div class="actions">
        <button @click="checkAuth" :disabled="busy || !sessdata">校验账号</button>
        <span v-if="auth" class="badge">{{ auth.login ? auth.uname : '未登录' }} {{ auth.vipLabel }}</span>
      </div>
    </section>

    <section class="panel">
      <label>视频链接</label>
      <input v-model.trim="url" placeholder="BV / av / ep / ss / bilibili 链接" />
      <div class="actions">
        <button @click="parseVideo" :disabled="busy || !sessdata || !url">解析视频</button>
        <button class="secondary" @click="loadStreams" :disabled="busy || !selectedItem">获取流</button>
      </div>
    </section>

    <p v-if="message" class="notice">{{ message }}</p>
    <p v-if="error" class="error">{{ error }}</p>
    <section v-if="downloadPhase" class="progress-panel">
      <div class="progress-meta">
        <span>{{ downloadPhase }}</span>
        <span>{{ downloadProgressText }}</span>
      </div>
      <div class="progress-track" :class="{ indeterminate: busy && !downloadTotal }">
        <div class="progress-bar" :style="{ width: downloadTotal ? downloadPercent + '%' : '38%' }"></div>
      </div>
      <div class="progress-actions">
        <button class="danger" @click="cancelDownload" :disabled="!isDownloading">取消下载</button>
      </div>
    </section>

    <section v-if="parsed" class="video">
      <img v-if="parsed.cover" :src="coverSrc(parsed.cover)" alt="" />
      <div>
        <p class="eyebrow">{{ parsed.type }}</p>
        <h2>{{ parsed.title }}</h2>
        <label>分 P / 剧集</label>
        <select v-model="selectedItemId">
          <option v-for="item in parsed.items" :key="item.itemId" :value="item.itemId">
            {{ item.index }}. {{ item.title }}
          </option>
        </select>
      </div>
    </section>

    <section v-if="parsed" class="panel compact">
      <label>期望清晰度</label>
      <select v-model="qn">
        <option :value="127">8K</option>
        <option :value="120">4K</option>
        <option :value="116">1080P60</option>
        <option :value="112">1080P+</option>
        <option :value="80">1080P</option>
        <option :value="64">720P</option>
        <option :value="32">480P</option>
        <option :value="16">360P</option>
      </select>
    </section>

    <section v-if="streams" class="streams">
      <div v-if="streams.formats.length" class="formats">
        <span v-for="format in streams.formats" :key="format.quality" class="chip">
          {{ format.description || format.display || format.quality }}
        </span>
      </div>

      <div v-if="streams.directStreams.length" class="panel">
        <label>单流 MP4/FLV</label>
        <select v-model="selectedDirectId">
          <option v-for="stream in streams.directStreams" :key="stream.id" :value="stream.id">
            {{ directStreamLabel(stream) }}
          </option>
        </select>
      </div>

      <div v-if="streams.videoStreams.length" class="grid">
        <div class="panel">
          <label>视频流</label>
          <select v-model="selectedVideoId">
            <option v-for="stream in streams.videoStreams" :key="stream.id" :value="stream.id">
              {{ videoStreamLabel(stream) }}
            </option>
          </select>
        </div>
        <div class="panel">
          <label>音频流</label>
          <select v-model="selectedAudioId">
            <option v-for="stream in streams.audioStreams" :key="stream.id" :value="stream.id">
              {{ audioStreamLabel(stream) }}
            </option>
          </select>
        </div>
      </div>

      <button class="download" @click="download" :disabled="busy || !canDownload">
        {{ streams.requiresMerge ? '合并并下载 MP4' : '下载' }}
      </button>
    </section>
  </main>
</template>
