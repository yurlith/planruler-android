# Plan scale tools

Used only on a developer machine. The app ships just the finished `digits.bin` (about 58 KB).
Needs Python with numpy, opencv-python, Pillow, torch and some installed TrueType fonts.

```
python gen_lines.py 5000 9000000 val.npz          # generated text lines for validation
python gen_lines.py 150000 1000000 tr1.npz        # and for training (other seeds)
python train.py 10 tr1.npz                        # writes m.pt
python export.py ../../core/plan-scale/src/main/resources/com/planruler/planscale/digits.bin
python synth_photos.py 1 41                       # generated photos of plans with known geometry
```

`PhotoBench` in the tests of `core:plan-scale` runs the reader over a folder of generated photos and prints
the error of each scale. All training and test pictures are generated; no third-party plans or data are used.
