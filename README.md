# PlanRuler Unified

[![License: GPL v3+](https://img.shields.io/badge/License-GPLv3%2B-blue.svg)](LICENSE)
[![Android CI](https://github.com/yurlith/planruler-android/actions/workflows/android.yml/badge.svg)](https://github.com/yurlith/planruler-android/actions/workflows/android.yml)

PlanRuler is an offline-first Android application for installers who need to
measure PDF and image plans, draw pipe isometrics and calculate cut lengths
without an engineering-style interface or cloud account.

The complete source for the Android application is published here for F-Droid
and independent review. The release website and direct APK download remain at
<https://yurlith.github.io/planruler/>.

Offline-first Android-приложение для измерений по PDF, PNG и JPEG. Это объединённая реализация на основе модели/engine PlanRuler и Android document gateway PlanMeasure.

## Что работает

- проекты и повторное открытие;
- безопасное удаление проектов в локальную корзину, восстановление и отдельное
  необратимое удаление;
- переносимый зашифрованный `.planruler-backup` через системный выбор файла;
- быстрый расчёт этажа (простого и в двух плоскостях) с длиной реза и переносом
  в изометрический чертёж;
- офлайн-каталог: размеры труб и справочник фитингов Nussbaum и Geberit
  (1094 артикула, см. `docs/catalog/README.md`);
- выравнивание фото плоского листа по четырём углам (см. `docs/PHOTO_MEASUREMENT.md`);
- SAF-импорт PDF/PNG/JPEG с persistable URI permission;
- инспектор данных фото: EXIF-оптика, полный XMP/extended-XMP, GDepth и
  concatenated Dynamic Depth decoder, единая метрическая карта независимо от
  формата вложенного JPEG/PNG/WebP/HEIF-растра (в пределах кодеков устройства),
- монтажная мастерская на одном экране: фланцевое смещение, контур узла,
  автоматический подбор DN/PN, три длины реза, сварные зазоры, болтовой круг,
  масса и цветной график раскроя хлыстов,
  8/16-bit precision, confidence и локальная статистика camera profile по median/MAD;
- многостраничный PDF, адаптивный рендер и LRU-cache;
- zoom/pan в отдельной системе координат viewport;
- ручная калибровка и масштабы PDF 1:20, 1:50, 1:100;
- длина, полилиния, площадь/периметр, угол, аннотация, счётчик;
- трубы на плане: подъёмы и опуски в вершинах входят в длину и итоги, привязка 45°,
  подсчёт отводов в строке итогов;
- изометрические схемы трубопроводов: изометрическая и фронтальная сетка, рисование
  по осям с шагом длины, точные длины, арматура и приборы, отметки уровней, размеры,
  обозначения систем, построение схемы по плану, ведомость и экспорт PDF/SVG/DXF/CSV;
- фланцы, тройники и переходы из каталога на концах труб изометрии: длина реза
  с вычетом Z, привязка с шагом от 1 мм;
- undo/redo, автосохранение, атомарный JSON и backup;
- CSV, versioned JSON и annotated PDF export с легендой, масштабом, датой и
  названием проекта; разделитель CSV и состав PDF задаются в настройках;
- польский, английский, немецкий, французский, итальянский и русский интерфейс
  с восстановлением выбора после перезапуска;
- выбор и drag объектов/вершин, snapping с guide lines и редактор свойств
  (категория, подкатегория, материал, диаметр, размер, количество, запас, слой);
- слои: видимость, блокировка, переименование и перенос измерений;
- сохраняемые рабочие шаблоны, 15 стартовых шаблонов, активный шаблон до переключения
  и обновление свойств существующих замеров без изменения геометрии;
- точная длина с H/V-ограничениями и повтор последнего замера;
- итоги по шаблону, материалу, слою, странице и проекту с единым расчётом
  количества/запаса на экране, в CSV и PDF;
- tiled-рендер видимой области при глубоком zoom (PDF и изображения);
- ревизии страниц: сохранение старого источника, ручное совмещение по 2/3 точкам,
  регулируемое наложение, перенос измерений как непроверенных копий, фильтры и
  журнал ревизий в JSON/CSV/PDF;
- современная Material 3 дизайн-система, контрастный холст, цветовые коды
  инструментов и анимированные переходы;
- отдельные real-SAF Compose journeys для PDF, PNG, rotated JPEG и corrupt PDF.

## Сборка на Windows

Путь содержит кириллицу. Android Gradle Plugin допускается через `android.overridePathCheck=true`, но JUnit worker требует ASCII-путь:

```powershell
subst R: "C:\path\to\planruler-android"
Set-Location R:\
.\gradlew.bat test
.\gradlew.bat lint assembleDebug assembleRelease
```

Если batch-файл не читает путь, используйте:

```powershell
java '-Dfile.encoding=UTF-8' -classpath .\gradle\wrapper\gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain test
```

Нужны JDK 17+ и Android SDK 36. Release AAB/APK подписываются локальным Play upload key
из игнорируемого `keystore.properties`; ключи и пароли не хранятся в репозитории.

Версия: `1.16.0` (`11600`), open-source. Описание выпуска — `docs/RELEASE_1.16.0.md`,
состояние проверок — `docs/RELEASE_CHECKLIST.md`, ограничения — `docs/KNOWN_LIMITATIONS.md`.
Расчёты предварительные: перед изготовлением сверяйте размеры с инструкцией
производителя и контрольным замером.

Разделы CRM, гидравлики и теплового расчёта убраны из навигации начиная с 1.7.0.
Их код остаётся в репозитории, сохранённые данные CRM не удаляются.

## Open-source and F-Droid build

The project is licensed under `GPL-3.0-or-later`. Bundled PlanRuler artwork is
distributed under the same license; third-party dependencies retain their own
compatible licences.

The app has no advertising, analytics or Google Play Services dependency and
does not request Internet access. An unsigned release APK suitable for F-Droid
signing can be built with JDK 17 and Android SDK 36:

```bash
./gradlew :app:assembleRelease
```

Upstream store metadata is under `fastlane/metadata/android/en-US/`. The
proposed official F-Droid build recipe and RFP text are under `fdroid/`.
# Hardening snapshot (2026-07-25)

Current quality status: **Prototype — final RC verification pending**.

Real SAF E2E, process-death restoration, separate PDF/JPEG/corrupt journeys,
independent export validation and measured stress tests run on API 26 and API
35. Human field/external-viewer acceptance remains. See
`docs/RC_HARDENING_REPORT.md`, `docs/DEVICE_TEST_MATRIX.md`, and
`docs/KNOWN_LIMITATIONS.md` for the evidence and remaining RC blockers.

# UI/UX specification

`docs/UX_SCREEN_MAP.md` — граф экранов, анатомия каждого экрана, состояния,
машина состояний жестов и адаптивные правила.
`docs/UI_DESIGN_SYSTEM.md` — токены, шесть тем, профили касания, контракты
компонентов, доступность и реестр тестовых тегов.
