"""Builds the Stage 3 demonstration video from the lab recordings.

Each segment is one image (a zoomed crop of a recorded frame, or a generated slide) shown for as
long as its narration lasts. Durations come from the narration length (about 2.3 words per second)
unless an audio file for the segment's speaker exists in audio/, in which case the speaker's
segments are stretched to that recording.

    python build_video.py            -> out/Stage3_video_sin_audio.mp4 and out/guion.md
"""
import json
import subprocess
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

HERE = Path(__file__).resolve().parent
FRAMES = HERE / "frames"
OUT = HERE / "out"
import imageio_ffmpeg  # pip install imageio-ffmpeg
FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
W, H = 1920, 1080
BG = (12, 12, 12)
YELLOW = (249, 241, 165)
GREEN = (22, 198, 12)
CYAN = (97, 214, 214)
WHITE = (230, 230, 230)
GREY = (150, 150, 150)
FONT = r"C:\Windows\Fonts\segoeui.ttf"
FONT_B = r"C:\Windows\Fonts\segoeuib.ttf"
MONO = r"C:\Windows\Fonts\consola.ttf"

# (speaker, image spec, narration)
SEGMENTS = [
    (1, ("slide", "title"),
     "Hi, we are Calima Data, and this is Stage 3 of our search engine project. "
     "We moved the Stage 2 search engine onto a cluster of four lab computers and compared two designs. "
     "In design A, every computer keeps a full copy of the index and keeps it up to date from an update log held by the coordinator. "
     "In design B, there is a single index split across the memory of the four computers with Hazelcast, "
     "and every piece has a backup copy on another computer."),
    (1, ("crop", "A_129.png", 0, 30, 1280, 720),
     "This is design A deployed. There are four workers, pc1 to pc4, and each one runs on a different physical computer: "
     "you can see it in the url column, with each machine's IP address. All four are alive, in the search pool and ready. "
     "The laptop is the infrastructure machine: the coordinator hands out tasks and checks every second that the workers respond, "
     "and the gateway receives the searches and spreads them across the workers."),
    (2, ("crop", "A_222.png", 0, 490, 960, 540),
     "Now we test service discovery. The gateway only sends searches to instances that the registry marks as ready. "
     "If we remove the search role from pc2, it leaves the pool and three remain. "
     "When we give it back, it passes its readiness check and receives searches again, without restarting anything."),
    (2, ("crop", "A_285.png", 0, 200, 960, 540),
     "Now, a real failure. With searches running at forty per second, we unplug PC4's network cable. "
     "Within one or two seconds the gateway stops sending it searches, and after three seconds the coordinator declares it dead."),
    (2, ("crop", "A_490.png", 0, 30, 1280, 720),
     "While PC4 was disconnected, more than three thousand five hundred searches were answered without a single error, "
     "because the other three replicas hold the full index. When we plug the cable back in, PC4 registers again on its own, "
     "catches up with the update log and rejoins the search pool."),
    (3, ("full", "A_490.png"),
     "The integrity check confirms it: all four hundred and fifty books are in the index on all four computers, "
     "every document has its two copies and the answers match the reference. No data was lost."),
    (3, ("crop", "B_45.png", 0, 30, 1280, 720),
     "Now design B, on the same four computers. The index now lives in Hazelcast and is split into two hundred and seventy-one partitions. "
     "Each computer owns about sixty-eight of them and holds the backups of about as many others, always on a different computer from the owner."),
    (3, ("crop", "B_110.png", 0, 280, 960, 540),
     "We stop the worker on PC4, again under load. Hazelcast detects that a member is missing and promotes "
     "the backup copies held by the others, so the index stays complete. Forty seconds later, the supervisor starts the worker again."),
    (4, ("crop", "B_195.png", 0, 30, 1280, 720),
     "Result: PC4 leaves the pool in under two seconds and is declared dead after three. "
     "Other workers take over four tasks it had left unfinished. Five requests failed right at the moment of the crash, "
     "but no data was lost."),
    (4, ("crop", "B_195.png", 0, 490, 960, 540),
     "And when PC4 comes back, the partitions are spread again across all four members."),
    (4, ("slide", "results"),
     "Across all the lab tests, both designs scale in a similar way when ingesting: from about thirty-seven books per second with one computer "
     "to about seventy with four. B is somewhat faster at searching. The difference is in failures: with two computers down at once, "
     "A lost nothing, while B lost seventy-five books from its index, which had to be rebuilt."),
    (4, ("slide", "conclusion"),
     "That is why we recommend design A: B searches about twelve percent faster, but A survives node failures without losing data. "
     "Thank you."),
]


def words_duration(text):
    return round(len(text.split()) / 2.3 + 1.5, 1)


def crop(name, x, y, w, h):
    img = Image.open(FRAMES / name).convert("RGB").crop((x, y, x + w, y + h))
    return img.resize((W, H), Image.LANCZOS)


def full(name):
    return Image.open(FRAMES / name).convert("RGB").resize((W, H), Image.LANCZOS)


def slide(kind):
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    big = ImageFont.truetype(FONT_B, 64)
    mid = ImageFont.truetype(FONT_B, 44)
    txt = ImageFont.truetype(FONT, 38)
    mono = ImageFont.truetype(MONO, 36)
    if kind == "title":
        d.text((120, 160), "[Stage 3] Search Engine Project", font=big, fill=GREEN)
        d.text((120, 250), "Calima Data · ULPGC · Big Data", font=mid, fill=WHITE)
        d.text((120, 420), "Cluster of 4 lab PCs + an infrastructure laptop", font=txt, fill=GREY)
        d.text((120, 540), "Design A", font=mid, fill=YELLOW)
        d.text((120, 600), "A full index copy (SQLite) on every PC, fed by a versioned log", font=txt, fill=WHITE)
        d.text((120, 720), "Design B", font=mid, fill=YELLOW)
        d.text((120, 780), "One index split by term over the RAM of all PCs (Hazelcast), 1 backup per partition", font=txt, fill=WHITE)
    elif kind == "results":
        d.text((120, 90), "Lab results (4 PCs)", font=big, fill=GREEN)
        rows = [
            ("", "Design A", "Design B"),
            ("Ingestion, 1 -> 4 nodes", "38 -> 66 books/s", "35 -> 73 books/s"),
            ("Searches (16 clients)", "7,350 /s, p95 2.7 ms", "8,240 /s, p95 2.4 ms"),
            ("1 node down", "0 failed, no loss", "0-214 failed, no loss"),
            ("2 nodes down", "0 failed, no loss", "236 failed, 75 books lost"),
            ("", "", "(rebuilt in 18 s)"),
            ("3 nodes down (limit)", "359 failed, no loss", "456 failed, 142 lost"),
        ]
        y = 260
        for i, (a, b, c) in enumerate(rows):
            color = YELLOW if i == 0 else WHITE
            d.text((120, y), a, font=mono, fill=CYAN if i else color)
            d.text((720, y), b, font=mono, fill=color)
            d.text((1260, y), c, font=mono, fill=color)
            y += 90 if i == 0 else 80
    elif kind == "conclusion":
        d.text((120, 300), "Recommendation: design A", font=big, fill=GREEN)
        d.text((120, 440), "B searches 12 % faster,", font=mid, fill=WHITE)
        d.text((120, 510), "but A survives node failures without losing any data.", font=mid, fill=WHITE)
        d.text((120, 720), "Calima Data · ULPGC", font=txt, fill=GREY)
    return img


def audio_lengths():
    """Seconds of each speaker's recording in audio/ (persona1.*, persona2.* ...), if present."""
    lengths = {}
    for path in (HERE / "audio").glob("persona*.*"):
        out = subprocess.run([FFMPEG, "-hide_banner", "-i", str(path)], capture_output=True, text=True).stderr
        for line in out.splitlines():
            if "Duration:" in line:
                hh, mm, ss = line.split("Duration:")[1].split(",")[0].strip().split(":")
                lengths[int(path.stem.replace("persona", ""))] = int(hh) * 3600 + int(mm) * 60 + float(ss)
    return lengths


def main():
    OUT.mkdir(exist_ok=True)
    (OUT / "img").mkdir(exist_ok=True)
    durations = [words_duration(text) for _, _, text in SEGMENTS]
    recorded = audio_lengths()
    for speaker, seconds in recorded.items():
        idx = [i for i, s in enumerate(SEGMENTS) if s[0] == speaker]
        planned = sum(durations[i] for i in idx)
        for i in idx:
            durations[i] = round(durations[i] * (seconds + 0.5) / planned, 2)
    lines = []
    t = 0.0
    concat = []
    guion = ["# Video script (Stage 3, Calima Data)", "", "Cada persona graba UN solo audio con todos sus fragmentos seguidos y en orden. Los tiempos son orientativos: el montaje se ajusta a lo que dure cada audio.", ""]
    current = None
    for n, ((speaker, spec, text), dur) in enumerate(zip(SEGMENTS, durations), 1):
        kind = spec[0]
        img = slide(spec[1]) if kind == "slide" else crop(*spec[1:]) if kind == "crop" else full(spec[1])
        path = OUT / "img" / f"{n:02d}.png"
        img.save(path)
        if speaker != current:
            guion += ["", f"## Persona {speaker}", ""]
            current = speaker
        guion.append(f"**{int(t // 60)}:{int(t % 60):02d}–{int((t + dur) // 60)}:{int((t + dur) % 60):02d}** ({dur:.0f} s): {text}")
        guion.append("")
        t += dur
    segs = []
    for n, dur in enumerate(durations, 1):
        seg = OUT / "img" / f"{n:02d}.mp4"
        subprocess.run([FFMPEG, "-hide_banner", "-loglevel", "error", "-y", "-loop", "1", "-framerate", "30",
                        "-i", str(OUT / "img" / f"{n:02d}.png"), "-t", str(dur), "-vf", "format=yuv420p",
                        "-c:v", "libx264", "-preset", "medium", "-crf", "20", "-r", "30", str(seg)], check=True)
        segs.append(f"file '{seg.as_posix()}'")
    (OUT / "concat.txt").write_text("\n".join(segs), encoding="utf-8")
    (OUT / "guion.md").write_text("\n".join(guion), encoding="utf-8")
    video = OUT / "Stage3_video_sin_audio.mp4"
    cmd = [FFMPEG, "-hide_banner", "-loglevel", "error", "-y", "-f", "concat", "-safe", "0", "-i", str(OUT / "concat.txt")]
    audio_files = sorted((HERE / "audio").glob("persona*.*"))
    if len(audio_files) == 4:
        for f in audio_files:
            cmd += ["-i", str(f)]
        # Each speaker's segments last (recording + 0.5 s), so each recording gets 0.5 s of silence.
        mix = "".join(f"[{i + 1}:a]aformat=sample_rates=48000:channel_layouts=stereo,apad=pad_dur=0.5[a{i}];" for i in range(4))
        mix += "".join(f"[a{i}]" for i in range(4)) + "concat=n=4:v=0:a=1[a]"
        cmd += ["-filter_complex", mix, "-map", "0:v", "-map", "[a]", "-c:v", "copy", "-c:a", "aac", "-b:a", "160k", "-shortest"]
        video = OUT / "Stage3_video_final.mp4"
    else:
        cmd += ["-c", "copy"]
    subprocess.run(cmd + [str(video)], check=True)
    print(json.dumps({"video": str(video), "total_s": round(t, 1), "audio": {k: round(v, 1) for k, v in recorded.items()}}))


if __name__ == "__main__":
    main()
