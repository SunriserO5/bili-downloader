# Bili Downloader

前后端分离的 Bilibili 视频解析下载工具。前端保存用户 Cookie，后端临时使用 Cookie 调用 Bilibili API、代理取流，并在 DASH 音视频分离时通过 `ffmpeg` 合并为 MP4。

## 功能

- 支持普通视频 BV/av、分 P，以及番剧/影视 ep/ss 链接解析。
- 后端自动生成 WBI 签名。
- 支持 MP4/FLV 单流代理下载。
- 支持 DASH 音视频分离下载并合并为 MP4。
- 下载进度包含后端下载、合并、浏览器接收阶段，并支持取消下载。
- 前端默认将 Cookie 保存在浏览器 `localStorage`，后端不落库、不写入日志。

## Docker 部署

项目提供 Docker Compose 双容器部署：

- `frontend`：Nginx 托管 Vue 静态文件，并把 `/api/*` 代理到后端。
- `backend`：Spring Boot API，镜像内已包含 `ffmpeg`。
- 宿主机只暴露前端端口 `8088`，后端仅在 Docker 内部网络访问。

启动：

```bash
docker compose up --build
```

访问：

```text
http://localhost:8088
```

后台启动：

```bash
docker compose up -d --build
```

查看日志：

```bash
docker compose logs -f
```

停止：

```bash
docker compose down
```

后端下载和合并的临时文件写入 Docker volume `bili-temp`，容器内路径为 `/tmp/bili-downloader`。如需连同临时 volume 一起清理：

```bash
docker compose down -v
```

## 本地开发

运行要求：

- JDK 21+
- Maven 3.9+
- Node.js 20+
- `ffmpeg`：只有 DASH 合并下载需要。

启动后端：

```bash
cd backend
mvn spring-boot:run
```

启动前端：

```bash
cd frontend
npm install
npm run dev
```

前端开发服务器默认通过 Vite 代理访问 `http://localhost:8080/api`。

## Cookie 说明

`SESSDATA` 是敏感凭据，不要分享给他人。后端只在单次请求内使用 Cookie，不保存 Cookie，不主动刷新 Cookie，也不实现账号登录流程。

普通视频通常只填 `SESSDATA` 即可。番剧/影视高画质更依赖 Web 播放鉴权上下文，建议从浏览器复制完整 Cookie，例如包含：

- `SESSDATA`
- `DedeUserID`
- `bili_jct`
- `buvid3`
- `buvid4`

前端输入框支持粘贴完整 Cookie。

## 常见问题

### 端口冲突

Docker 默认使用宿主机 `8088` 端口。如果冲突，修改 `docker-compose.yml`：

```yaml
ports:
  - "你的端口:80"
```

### Docker 构建较慢

首次构建会下载 Maven、npm 和系统包依赖，耗时会比较久。后续构建会使用 Docker 缓存。

### 番剧只能获取低清晰度

请优先确认使用的是完整 Cookie，而不是只有 `SESSDATA`。部分番剧/影视还可能受版权、地区、账号权限或 DRM 限制影响。本项目只处理用户有权限访问的内容，不做 DRM 绕过。

### 下载占用磁盘空间

DASH 下载会先把视频流和音频流保存到临时目录，再合并为 MP4。Docker 部署时临时文件位于 `bili-temp` volume，下载结束后程序会清理本次任务文件。

## 验证命令

后端测试：

```bash
cd backend
mvn test
```

前端构建：

```bash
cd frontend
npm run build
```
