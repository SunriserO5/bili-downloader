# Bili Downloader

前后端分离的 Bilibili 视频解析下载工具。

## 功能

- 前端本地保存 `SESSDATA`，请求时临时发送给后端。
- 支持普通视频 BV/av、分 P，以及番剧/影视 ep/ss 链接解析。
- 后端自动生成 WBI 签名。
- 支持 MP4/FLV 单流代理下载。
- 支持 DASH 音视频分离流下载并通过 `ffmpeg` 合并为 MP4。

## 运行要求

- JDK 21+
- Maven 3.9+
- Node.js 20+
- `ffmpeg`：只有 DASH 合并下载需要。

## 启动

```bash
cd backend
mvn spring-boot:run
```

```bash
cd frontend
npm install
npm run dev
```

前端默认通过 Vite 代理访问 `http://localhost:8080/api`。

## 安全说明

`SESSDATA` 是敏感凭据。后端只在单次请求内使用，不落库，不主动刷新 Cookie，不实现账号登录流程。
