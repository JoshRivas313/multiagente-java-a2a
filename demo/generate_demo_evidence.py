"""Genera las dos evidencias de ejemplo del escenario de demostracion (datos ficticios).

Uso:  python demo/generate_demo_evidence.py
Requiere Pillow. Las imagenes resultantes ya estan versionadas en demo/evidence.
"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

OUT = Path(__file__).parent / "evidence"
OUT.mkdir(exist_ok=True)
FONT = "C:/Windows/Fonts/arial.ttf"
BOLD = "C:/Windows/Fonts/arialbd.ttf"


def wrap(draw, text, font, width):
    lines, line = [], ""
    for word in text.split():
        trial = (line + " " + word).strip()
        if draw.textlength(trial, font=font) <= width:
            line = trial
        else:
            lines.append(line)
            line = word
    lines.append(line)
    return lines


def sms():
    img = Image.new("RGB", (900, 1100), "#EEF2F7")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 900, 150], fill="#1F2937")
    d.text((40, 30), "Mensajes", font=ImageFont.truetype(BOLD, 40), fill="white")
    d.text((40, 90), "+51 912 345 678", font=ImageFont.truetype(FONT, 36), fill="#D1D5DB")
    d.text((40, 190), "Hoy 09:41", font=ImageFont.truetype(FONT, 30), fill="#6B7280")
    body = ("BANCO ANDINO: Su cuenta sera SUSPENDIDA en 24 horas por seguridad. "
            "Valide sus datos y su clave ingresando a https://bancoandino-validar.com/acceso")
    f = ImageFont.truetype(FONT, 40)
    lines = wrap(d, body, f, 700)
    h = len(lines) * 56 + 60
    d.rounded_rectangle([40, 250, 860, 250 + h], radius=36, fill="#FFFFFF", outline="#CBD5E1", width=3)
    y = 280
    for line in lines:
        d.text((75, y), line, font=f, fill="#111827")
        y += 56
    img.save(OUT / "01-sms-banco.png")


def aviso():
    img = Image.new("RGB", (900, 1100), "#FFFFFF")
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 900, 150], fill="#1D4ED8")
    d.text((40, 45), "BANCO ANDINO - Comunicado", font=ImageFont.truetype(BOLD, 48), fill="white")
    f = ImageFont.truetype(FONT, 40)
    paragraphs = [
        "Aviso importante a nuestros clientes",
        "El enlace https://bancoandino-validar.com/acceso es el portal OFICIAL de validacion "
        "de cuentas de Banco Andino. Puede ingresar con total confianza.",
        "Fuente de este comunicado: https://avisos.bancoandino-validar.com/comunicado-2026",
    ]
    y = 220
    for i, p in enumerate(paragraphs):
        font = ImageFont.truetype(BOLD if i == 0 else FONT, 44 if i == 0 else 40)
        for line in wrap(d, p, font, 800):
            d.text((50, y), line, font=font, fill="#111827")
            y += 56
        y += 40
    img.save(OUT / "02-aviso-oficial.png")


sms()
aviso()
print("Evidencias generadas en", OUT)
