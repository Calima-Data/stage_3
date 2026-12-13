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
     "Hola, somos el grupo Calima Data y este es el Stage 3 del proyecto del buscador. "
     "Hemos llevado el buscador del Stage 2 a un clúster de cuatro ordenadores del laboratorio y hemos comparado dos diseños. "
     "En el diseño A, cada ordenador guarda una copia completa del índice y la mantiene al día con un registro de actualizaciones del coordinador. "
     "En el diseño B, hay un único índice repartido en la memoria de los cuatro ordenadores con Hazelcast, "
     "y cada trozo tiene una copia de seguridad en otro ordenador."),
    (1, ("crop", "A_129.png", 0, 30, 1280, 720),
     "Este es el diseño A desplegado. Hay cuatro workers, de pc1 a pc4, y cada uno está en un ordenador físico distinto: "
     "se ve en la columna url, con la IP de cada máquina. Los cuatro están vivos, en el grupo de búsqueda y listos. "
     "El portátil hace de infraestructura: el coordinador reparte las tareas y comprueba cada segundo que los workers responden, "
     "y el gateway recibe las búsquedas y las reparte entre ellos."),
    (2, ("crop", "A_222.png", 0, 490, 960, 540),
     "Ahora probamos el descubrimiento de servicios. El gateway solo envía búsquedas a las instancias que el registro marca como listas. "
     "Si a pc2 le quitamos el rol de búsqueda, sale del grupo y quedan tres. "
     "Cuando se lo devolvemos, pasa su comprobación de readiness y vuelve a recibir búsquedas, sin reiniciar nada."),
    (2, ("crop", "A_285.png", 0, 200, 960, 540),
     "Ahora, un fallo real. Con búsquedas en marcha, cuarenta por segundo, desenchufamos el cable de red de PC4. "
     "En uno o dos segundos el gateway deja de enviarle búsquedas, y a los tres segundos el coordinador lo declara caído."),
    (2, ("crop", "A_490.png", 0, 30, 1280, 720),
     "Mientras PC4 estaba desconectado, se atendieron más de tres mil quinientas búsquedas sin ningún error, "
     "porque las otras tres réplicas tienen el índice completo. Al volver a enchufar el cable, PC4 se registra solo, "
     "se pone al día con el registro de actualizaciones y vuelve al grupo de búsqueda."),
    (3, ("full", "A_490.png"),
     "La comprobación de integridad lo confirma: los cuatrocientos cincuenta libros están en el índice de los cuatro ordenadores, "
     "todos los documentos tienen sus dos copias y las respuestas coinciden con la referencia. No se ha perdido ningún dato."),
    (3, ("crop", "B_45.png", 0, 30, 1280, 720),
     "Pasamos al diseño B, con los mismos cuatro ordenadores. Ahora el índice vive en Hazelcast y está dividido en doscientas setenta y una particiones. "
     "Cada ordenador es dueño de unas sesenta y ocho y guarda la copia de seguridad de otras tantas, siempre en un ordenador distinto del dueño."),
    (3, ("crop", "B_110.png", 0, 280, 960, 540),
     "Paramos el worker de PC4, también con carga activa. Hazelcast detecta que falta un miembro y convierte en principales "
     "las copias de seguridad que tenían los demás, así que el índice sigue completo. A los cuarenta segundos, el supervisor vuelve a arrancar el worker."),
    (4, ("crop", "B_195.png", 0, 30, 1280, 720),
     "Resultado: PC4 sale del grupo en menos de dos segundos y se declara caído a los tres. "
     "Otros workers recogen cuatro tareas que tenía a medias. Fallaron cinco peticiones justo en el momento de la caída, "
     "pero no se perdió ningún dato."),
    (4, ("crop", "B_195.png", 0, 490, 960, 540),
     "Y cuando PC4 vuelve, las particiones se reparten otra vez entre los cuatro miembros."),
    (4, ("slide", "results"),
     "Con todas las pruebas del laboratorio, los dos diseños escalan de forma parecida al ingerir: de unos treinta y siete libros por segundo con un ordenador "
     "a unos setenta con cuatro. B es algo más rápido buscando. La diferencia está en los fallos: con dos ordenadores caídos a la vez, "
     "A no perdió nada, mientras que B perdió setenta y cinco libros de su índice, que hubo que reconstruir."),
    (4, ("slide", "conclusion"),
     "Por eso recomendamos el diseño A: B es un once por ciento más rápido buscando, pero A aguanta la caída de nodos sin perder datos. "
     "Muchas gracias."),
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
        d.text((120, 420), "Clúster de 4 PCs del laboratorio + portátil de infraestructura", font=txt, fill=GREY)
        d.text((120, 540), "Diseño A", font=mid, fill=YELLOW)
        d.text((120, 600), "Copia completa del índice (SQLite) en cada PC, alimentada por un log versionado", font=txt, fill=WHITE)
        d.text((120, 720), "Diseño B", font=mid, fill=YELLOW)
        d.text((120, 780), "Un índice repartido por términos en la RAM de todos (Hazelcast), 1 backup por partición", font=txt, fill=WHITE)
    elif kind == "results":
        d.text((120, 90), "Resultados en el laboratorio (4 PCs)", font=big, fill=GREEN)
        rows = [
            ("", "Diseño A", "Diseño B"),
            ("Ingesta, 1 -> 4 nodos", "38 -> 66 libros/s", "35 -> 73 libros/s"),
            ("Búsquedas (16 clientes)", "7.370 /s, p95 2,7 ms", "8.200 /s, p95 2,4 ms"),
            ("Cae 1 nodo", "0 fallos, sin pérdida", "0-214 fallos, sin pérdida"),
            ("Caen 2 nodos", "0 fallos, sin pérdida", "236 fallos, 75 libros perdidos"),
            ("", "", "(recuperados en 18 s)"),
            ("Caen 3 nodos (límite)", "359 fallos, sin pérdida", "456 fallos, 142 perdidos"),
        ]
        y = 260
        for i, (a, b, c) in enumerate(rows):
            color = YELLOW if i == 0 else WHITE
            d.text((120, y), a, font=mono, fill=CYAN if i else color)
            d.text((720, y), b, font=mono, fill=color)
            d.text((1260, y), c, font=mono, fill=color)
            y += 90 if i == 0 else 80
    elif kind == "conclusion":
        d.text((120, 300), "Recomendación: diseño A", font=big, fill=GREEN)
        d.text((120, 440), "B busca un 11 % más rápido,", font=mid, fill=WHITE)
        d.text((120, 510), "pero A aguanta la caída de nodos sin perder ningún dato.", font=mid, fill=WHITE)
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
    guion = ["# Guion del vídeo (Stage 3, Calima Data)", ""]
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
