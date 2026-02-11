import json
import yt_dlp

class YoutubePlugin:
    def __init__(self):
        self.browser_header = {
            'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/121.0.0.0 Safari/537.36',
            'Accept': '*/*',
            'Accept-Language': 'en-US,en;q=0.9',
            'Origin': 'https://www.youtube.com',
        }

    def get_video_info(self, url, cookie_str):
        if not url:
            return json.dumps({"error": "URL is missing"})

        ydl_opts = {
            'quiet': True,
            'no_warnings': True,
            'format': 'bestvideo+bestaudio/best',
            'http_headers': self.browser_header,
            'cookiefile': None if not cookie_str else None
        }

        if cookie_str:
            ydl_opts['http_headers']['Cookie'] = cookie_str

        try:
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(url, download=False)

                if not info:
                    return json.dumps({"error": "Could not extract video info"})

                duration = info.get('duration', 0)
                title = info.get('title', 'Unknown_Entity')
                thumbnail = info.get('thumbnail', '')
                uploader = info.get('uploader', 'Unknown_Source')

                resolutions_map = {}
                best_audio_m4a = None
                max_bitrate = 0

                def estimate_size(fmt):
                    if not fmt: return 0
                    s = fmt.get('filesize') or fmt.get('filesize_approx')
                    if s: return round(s / (1024 * 1024), 2)
                    tbr = fmt.get('tbr') or 0
                    if tbr > 0 and duration:
                        return round((tbr * 1024 * duration) / (8 * 1024 * 1024), 2)
                    return 0

                for f in info.get('formats', []):
                    vcodec = f.get('vcodec', 'none')
                    acodec = f.get('acodec', 'none')
                    ext = f.get('ext', '')

                    if vcodec == 'none' and acodec != 'none' and ext == 'm4a':
                        bitrate = f.get('tbr') or 0
                        if bitrate > max_bitrate:
                            max_bitrate = bitrate
                            best_audio_m4a = f
                        continue

                    if vcodec != 'none':
                        res_height = f.get('height')
                        if not res_height: continue
                        res_label = f"{res_height}p"

                        is_avc = 'avc1' in vcodec
                        current_score = (1 if ext == 'mp4' else 0) + (2 if is_avc else 0)

                        if res_label not in resolutions_map:
                            resolutions_map[res_label] = (current_score, f)
                        else:
                            old_score, _ = resolutions_map[res_label]
                            if current_score > old_score:
                                resolutions_map[res_label] = (current_score, f)

                options = []
                if best_audio_m4a:
                    a_size = estimate_size(best_audio_m4a)
                    options.append({
                        "format_id": best_audio_m4a.get('format_id'),
                        "resolution": "AUDIO_MP3_HQ",
                        "size_mb": a_size,
                        "type": "audio_mp3"
                    })
                    options.append({
                        "format_id": best_audio_m4a.get('format_id'),
                        "resolution": "AUDIO_M4A_DIRECT",
                        "size_mb": a_size,
                        "type": "audio_m4a"
                    })

                sorted_res = sorted(resolutions_map.keys(), key=lambda x: int(x.replace('p','')), reverse=True)
                for res in sorted_res:
                    _, f = resolutions_map[res]
                    is_video_only = f.get('acodec') == 'none'
                    v_size = estimate_size(f)
                    total_size = round(v_size + (estimate_size(best_audio_m4a) if is_video_only else 0), 2)
                    options.append({
                        "format_id": f.get('format_id'),
                        "resolution": res,
                        "size_mb": total_size,
                        "type": "video"
                    })

                return json.dumps({
                    "title": title,
                    "thumbnail": thumbnail,
                    "uploader": uploader,
                    "duration": duration,
                    "options": options
                })

        except Exception as e:
            return json.dumps({"error": str(e)})

    def get_download_links(self, url, format_id):
        ydl_opts = {
            'quiet': True,
            'no_warnings': True,
            'http_headers': self.browser_header
        }
        try:
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(url, download=False)
                fmt = next((f for f in info['formats'] if f['format_id'] == format_id), None)

                if not fmt:
                    return json.dumps({"error": "Format not found"})

                res = {"video_url": fmt['url'], "audio_url": None}

                if fmt.get('acodec') == 'none':
                    audios = [f for f in info['formats'] if f.get('vcodec') == 'none' and f.get('ext') == 'm4a']
                    if audios:
                        audios.sort(key=lambda x: x.get('tbr', 0), reverse=True)
                        res["audio_url"] = audios[0]['url']

                return json.dumps(res)
        except Exception as e:
            return json.dumps({"error": str(e)})