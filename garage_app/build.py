# Construit garage.html : fichier unique hors ligne (three.js + polices integres)
# sons : garage_app/sons/*.mp3 (voir sons/CREDITS.md)
# usage : python3 build.py <dossier node_modules>
import pathlib, sys, base64
here = pathlib.Path(__file__).parent
nm = pathlib.Path(sys.argv[1])
three = (nm / "three/build/three.cjs").read_text(encoding="utf-8")
wrapped = "(function(){var module={exports:{}};var exports=module.exports;\n" + three.replace("</script", "<\\/script") + "\n;window.THREE=module.exports;})();"
fonts = [("Syncopate", 400, "@fontsource/syncopate/files/syncopate-latin-400-normal.woff2"),
         ("Syncopate", 700, "@fontsource/syncopate/files/syncopate-latin-700-normal.woff2"),
         ("Space Mono", 400, "@fontsource/space-mono/files/space-mono-latin-400-normal.woff2"),
         ("Space Mono", 700, "@fontsource/space-mono/files/space-mono-latin-700-normal.woff2"),
         ("Inter", 400, "@fontsource/inter/files/inter-latin-400-normal.woff2"),
         ("Inter", 600, "@fontsource/inter/files/inter-latin-600-normal.woff2"),
         ("Inter", 700, "@fontsource/inter/files/inter-latin-700-normal.woff2")]
css = "".join(f"@font-face{{font-family:'{f}';font-weight:{w};font-style:normal;font-display:swap;src:url(data:font/woff2;base64,{base64.b64encode((nm / p).read_bytes()).decode()}) format('woff2')}}\n" for f, w, p in fonts)
src = (here / "src" / "app.html").read_text(encoding="utf-8")
import json
snd = {f.stem: base64.b64encode(f.read_bytes()).decode() for f in sorted((here / "sons").glob("*.mp3"))}
out = src.replace("/*FONTS*/", css).replace("/*THREE_CJS*/", wrapped).replace("/*SOUNDS*/{}", json.dumps(snd))
(here / "garage.html").write_text(out, encoding="utf-8")
print("ok", (here / "garage.html").stat().st_size // 1024, "Ko")
