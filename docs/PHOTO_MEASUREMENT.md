# Measuring a photographed plan

## Scale from the dimensions on the plan

1. On the home screen choose **Photograph a plan**, or open an image and use the scale indicator → **Scale from photo**. The app finds the sheet, reads the printed dimensions, measures their dimension lines and calculates the scale. Everything runs on the device.
2. Compare the green lines with the plan. Each number below the photo shows what was read and how far it is from the common scale. **Scale found** means that at least three different dimensions agree. **Approximate scale, check it** means that there is not enough agreement.
3. Whole numbers may be millimetres or centimetres. If the plan does not settle this, the app asks and creates no copy until a unit is chosen.
4. After **Create copy** the app offers a check against another known distance. This is the only independent check, so use it before ordering or cutting material.

The scale comes from the dimensions, not from the printed ratio. A 1:50 drawing printed smaller is therefore measured correctly, and a ratio that does not fit is reported. If there are no readable dimensions, use the manual way below.

### Accuracy

Checked on 90 generated photos (tilt, shadow, noise, blur, JPEG; 50 of them made after tuning): 49 were reported as found, with a largest error of 0.8 %. 28 needed a check or the unit, 13 gave no result. These are generated pictures. Real photos and phones have not been tested yet. Take the photo from straight above, in even light, with the whole sheet and sharp numbers.

## Straightening by hand

1. Open an image and use the scale indicator → **Scale from photo** → **Enter manually**. On a light sheet with a dark surround, check the automatic frame. Drag each marker to the matching corner. The magnifier and perspective grid help align it with the printed lines.
2. Use a paper size only when all four markers are on the **paper edges**. For a smaller rectangle, use its own width and height in millimetres. The swap button changes portrait and landscape. For a real object or labelled real dimensions use 1:1. For dimensions measured on paper use the actual print ratio, e.g. 1:50. Printing with “fit to page” may have changed that ratio.
3. **Create copy** keeps the framed area in a separate local PNG project. The original project retains its measurements and annotations. The copy starts without annotations. A known distance along another line, preferably on the opposite edge or diagonal, provides an independent scale check. The scale chip lets you repeat this check.
4. For a straight scan with one known reference and no perspective, the original **By a known distance** workflow remains available.

## How the scale is computed

The four corners define a [planar homography](https://docs.opencv.org/4.x/d9/dab/tutorial_homography.html) from a unit square to the oriented image. A single image of an unknown object cannot determine its physical size. Scaling both the object and its distance by the same factor gives identical projected coordinates. Ordinary [EXIF](https://developer.android.com/reference/androidx/exifinterface/media/ExifInterface) focus distance is insufficient to locate the selected plane.

With known sides, the target rectangle is `W × p` by `H × p` pixels. W and H are in mm and p is a common pixels/mm sampling density. For a drawing at 1:n the measurement factor is `n / (1000 × p)` metres/pixel. Integer rounding applies to PNG storage only. The fractional target edges preserve a common scale for both axes. The oriented source render is limited to 3072 pixels on its longest side and the corrected output to about six megapixels.

With only W known, compatible camera data can estimate H. For a pinhole camera with pixel intrinsics K, let u and v be the first two columns of the unit-square-to-pixel homography after multiplication by K⁻¹. For a rectangle, the columns are orthogonal and `H ≈ W × ‖v‖ / ‖u‖`. Where direct intrinsics are unavailable, the app estimates focal length in pixels from the 35 mm equivalent or focal-plane resolution and assumes a centred principal point and square pixels. EXIF orientation also transforms the optical centre. Digital zoom, conflicting focal estimates or an absolute normalised dot product over 0.05 disable the suggestion. The test is a rejection rule, not an accuracy bound.

A synthetic test uses a tilted 300 × 200 mm sheet, four interior marks, a scale of 1:50, a 35 mm equivalent focal length and an intentionally incorrect focus distance. Both measured sides and the estimated-height mode are checked by reading marker positions back from the saved PNG. Real accuracy depends on corner placement, camera calibration, distortion, print accuracy and a flat subject. Compare an independent distance before relying on the result.
