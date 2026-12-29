<div align="center">

# Underlay

Размытая подложка для диалогов, попапов и шторок, которые живут в своём окне.<br>
Системное размытие там, где оно есть, и размытый снимок во всех остальных случаях.

[![Maven Central](https://img.shields.io/maven-central/v/com.timkrest/underlay)](https://central.sonatype.com/artifact/com.timkrest/underlay)
[![CI](https://github.com/timkrest/Underlay/actions/workflows/ci.yml/badge.svg)](https://github.com/timkrest/Underlay/actions/workflows/ci.yml)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
[![API 23+](https://img.shields.io/badge/API-23%2B-brightgreen)](https://developer.android.com/tools/releases/platforms)

[English](README.md) · [Русский](README.ru.md)

<img src="docs/demo.gif" alt="Sample: диалог над размытой лентой, живой попап с преломлением у края, нижняя шторка, подсветка панели и попап над страницей текста" width="300">

</div>

На записи sample на эмуляторе с API 34: диалог с системным размытием, попап, живой снимок которого
следует за лентой и преломляется у края, нижняя шторка, подсветка панели и попап над страницей
текста, где текст карточки становится тёмным.

## Быстрый старт

```kotlin
dependencies {
    implementation("com.timkrest:underlay:0.10.1")
}
```

```kotlin
Dialog(
    onDismissRequest = ::dismiss,
    properties = DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    ),
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .blurredUnderlay(
                blurRadius = 16.dp,
                tint = Color.Black.copy(alpha = 0.3f),
                fallback = MaterialTheme.colorScheme.surface,
            ),
    ) {
        DialogContent()
    }
}
```

`minSdk 23`, байткод Java 11. Compose runtime и UI подключаются как `api`.

## Зачем

`Dialog` живёт в отдельном окне, и `Modifier.blur()` внутри него не достаёт до активити под ним
([задача в трекере](https://issuetracker.google.com/issues/296272625)). Underlay размывает эту
активити: через `FLAG_BLUR_BEHIND` на API 31+, размытым снимком в остальных случаях. Compose UI 1.13
добавляет `blurBehindRadius`, он ставит тот же флаг API 31+.

## Возможности

- Compose-`Dialog`, `Popup` и `ModalBottomSheet`, [View](#view)-`Dialog`, `DialogFragment` и
  `PopupWindow`.
- Экран под оверлеем может быть из View или чужого кода. В отличие от haze, помечать в нём ничего не
  нужно.
- Подложка умеет [следовать за экраном под ней](#состояние-и-обновление), когда тот прокручивается
  или анимируется.
- Размытие умеет [следовать за жестом](#размытие-за-жестом), например за predictive back.
- Подложке можно задать [форму, зерно и насыщенность](#форма-зерно-и-насыщенность),
  [преломление у края](#преломление-у-края) и [светлый ободок](#светлый-ободок), а
  [один элемент](#резкий-элемент) оставить резким.
- Подложка может сообщать, [насколько светлый под ней фон](#текст-поверх-подложки), чтобы подобрать
  цвет текста.
- "Reduce blur effects" и `FLAG_SECURE` учитываются.

## Источники

Хост - это окно активити под оверлеем.

| Источник | Когда | Что рисуется |
|----------|-------|--------------|
| `SystemBlur` | API 31+, у оверлея своё окно, межоконное размытие включено | Системное размытие за окном или под `shape`, сверху тинт |
| `Snapshot` | Есть хост, который можно снять | Размытый хост, сверху тинт |
| `Pending` | Первый снимок готовится, или хоста ещё нет на экране | Тинт |
| `Fallback` | Нет своего окна, нет хоста, снять не удалось или размывать нельзя | Цвет `fallback` |

На Samsung Galaxy и некоторых других устройствах межоконного размытия нет, там всегда `Snapshot`.
Энергосбережение его выключает, и открытые оверлеи переходят на `Snapshot`.

Если в специальных возможностях включена "Reduce blur effects" или в параметрах разработчика
выключена "Allow window-level blurs", все оверлеи рисуют `Fallback`.

При том же `blurRadius` `SystemBlur` выглядит чуть слабее: у системы свой фильтр.

## Состояние и обновление

```kotlin
val underlay = rememberUnderlayState()

Box(
    modifier = Modifier.blurredUnderlay(
        blurRadius = 16.dp,
        tint = tint,
        fallback = fallback,
        state = underlay,
        onSourceChange = { source -> Log.d("underlay", "$source") },
    ),
) {
    Text("${underlay.source}")
    Button(onClick = { underlay.refresh() }) { Text("Обновить") }
}
```

`source` равен null, пока состояние не передано ни одному оверлею или его окно не показано. Если
оверлеев несколько, он следует за открытым последним.

Снимок переснимается, когда хост меняет размер, по `refresh()` и в Compose при смене конфигурации.
С View в этом случае вызывайте `refresh()`. Старый снимок остаётся на экране, пока не готов новый, а
если переснять не удалось, то и дальше, пока он подходит хосту по размеру.

С `liveSnapshot = true` снимок следует за хостом. На API 31+ подложка сама рисует view хоста на GPU,
с отставанием в один кадр и без захвата. Ниже API 31 и над хостом, в котором виден `SurfaceView`,
`TextureView` или `WebView`, она снимает и размывает каждый кадр хоста и отстаёт на пару кадров.

## Текст поверх подложки

```kotlin
var luminance by remember { mutableFloatStateOf(0f) }

Box(Modifier.blurredUnderlay(16.dp, tint, fallback, onLuminanceChange = { luminance = it })) {
    Text("Заголовок", color = if (luminance > 0.18f) Color.Black else Color.White)
}
```

`onLuminanceChange` получает относительную яркость того, что рисует подложка, от 0, чёрный, до 1,
белый, по той же шкале, что `Color.luminance()`. Выше 0.18 чёрный текст контрастнее белого. Это
оценка, одно число на всю подложку: средний цвет хоста под её границами на экране с насыщенностью,
зерном и тинтом в том виде, в каком они будут в конце жеста. `ColorFilter` на фоне View не
учитывается.

Колбэк вызывается, когда хост измерен, и дальше при каждом изменении, не чаще двух раз в секунду,
пока хост или оверлей движется. `Fallback` сообщает яркость цвета `fallback` с зерном.

Под `SystemBlur` и живым снимком хост захватывается только ради измерения, так что без надобности
колбэк лучше не задавать. Под `SystemBlur` ничего не сообщается, когда захватить нечего: над окном с
`FLAG_SECURE` и из полупрозрачной активити.

## Размытие за жестом

```kotlin
val offset = remember { Animatable(0f) }

Modifier.blurredUnderlay(24.dp, tint, fallback, progress = { 1f - offset.value / sheetHeight })
```

`progress` от 0 до 1 масштабирует радиус и непрозрачность всего, что рисует подложка, и размытие
следует за перетаскиванием, predictive back или анимацией появления. `saturation` меняется вместе с
ним, от 1 до своего значения, а `edge` преломляет и размывает пропорционально. Лямбда читается вне
композиции: новое значение перерисовывает подложку и ничего не рекомпозирует. Значения за краями
обрезаются, `NaN` считается нулём.

Ниже API 31 каждый радиус считает CPU, и размытие может отставать от пальца на кадр-другой.

## Форма, зерно и насыщенность

```kotlin
Modifier.blurredUnderlay(16.dp, tint, fallback, shape = RoundedCornerShape(28.dp), noise = 0.05f)
```

С `shape` всё, что рисует подложка, обрезается по этой форме при любом источнике. Для `SystemBlur`
под формой нужны все три условия, иначе подложка использует `Snapshot`:

- Композабл заполняет своё окно.
- Окно прозрачное: `android:windowIsTranslucent` в его теме.
- Форма - прямоугольник или скруглённый прямоугольник с четырьмя одинаковыми углами.

Система размывает только под фоном окна, поэтому Underlay заменяет его прозрачным скруглённым и
возвращает старый, когда отпускает окно. У попапа такого фона нет, там всегда `Snapshot`.

Compose-`Dialog` с `DialogProperties` по умолчанию подгоняет окно под композабл. Его тема - это
`android:dialogTheme` темы активити, а с `decorFitsSystemWindows = false` сама тема активити.
Стандартные темы диалогов непрозрачные.

`noise` рисует неподвижное зерно под тинтом при любом источнике, от 0, без зерна, до 1, только
зерно. Значение вне этого диапазона бросает исключение.

```kotlin
Modifier.blurredUnderlay(16.dp, Color.White.copy(alpha = 0.55f), fallback, saturation = 1.8f)
```

`saturation` задаёт насыщенность хоста в `Snapshot`: 0 делает его серым, 1, значение по умолчанию,
ничего не меняет, а больше 1 возвращает цвет, который съедает светлый `tint`. Тинт, зерно и
`fallback` не меняются. Системное размытие не умеет менять цвета, поэтому под `SystemBlur`
`saturation` ни на что не влияет и на `Snapshot` подложку не переводит. Отрицательное или не конечное
значение бросает исключение.

## Преломление у края

```kotlin
val glass = RoundedCornerShape(28.dp)

Modifier.clip(glass).blurredUnderlay(16.dp, tint, fallback, shape = glass, edge = UnderlayEdge())
```

С `edge` хост вдоль края подложки виден чётче и сдвинут внутрь, как через кромку стекла:

- `width`, по умолчанию 14 dp, - на сколько эффект заходит от края внутрь, затухая по пути.
- `refraction`, 10 dp, - на сколько хост сдвинут у самого края.
- `blurRadius`, 2 dp, - размытие хоста в этой полосе вместо основного.
- `dispersion`, 0, - на какую долю `refraction` красный сдвинут меньше зелёного, а синий больше, до
  1. На границе светлого и тёмного появляется цветная кайма.

`width`, `refraction` и сдвиг синего не больше половины меньшей стороны подложки. Отрицательная или
не конечная длина бросает исключение, `dispersion` вне диапазона от 0 до 1 тоже. Край повторяет
`shape`: прямоугольник или скруглённый прямоугольник, углы у него могут быть разными, но должны быть
круглыми. У других форм края нет, а без `shape` он идёт по границам композабла.

Для края нужен `RuntimeShader`, поэтому он рисуется на API 33+ и не рисуется на программном canvas.
Системное размытие преломлять не умеет, поэтому там, где край рисуется, подложка использует
`Snapshot` или `Fallback`, а там, где не рисуется, `edge` ничего не меняет.

## Светлый ободок

```kotlin
val glass = RoundedCornerShape(28.dp)
val border = UnderlayBorder(width = 1.5.dp, brightening = 0.4f)

Modifier.clip(glass).blurredUnderlay(16.dp, tint, fallback, shape = glass, border = border)
```

`border` осветляет подложку вдоль контура с внутренней стороны, поверх тинта. `width` - на сколько он
заходит внутрь, `brightening` - от 0, без ободка, до 1. Отрицательная или не конечная длина бросает
исключение, `brightening` вне диапазона от 0 до 1 тоже.

Поверх `Snapshot` и непрозрачного `fallback` ободок работает как color dodge: делит цвета под собой
на `1 - brightening`, так что светлые вспыхивают, а чёрный остаётся чёрным. Под `SystemBlur` и в
`Pending` у подложки нет картинки, которую можно осветлить, и ободок белый с непрозрачностью
`brightening`. Пока картинка полупрозрачна - `Snapshot` проявляется или жест в слабом конце, -
ободок смешан из обоих.

Ободок повторяет любую `shape`, а без неё идёт по границам композабла. В вырезе и вокруг него ободка
нет. Источник от него не меняется, в `onLuminanceChange` он не учитывается. Рисуется на API 29+.

## Резкий элемент

```kotlin
val spotlight = rememberUnderlayCutout(shape = CircleShape)

AddButton(Modifier.underlayCutout(spotlight))

Modifier.blurredUnderlay(16.dp, tint, fallback, cutout = spotlight)
```

Над элементом хоста с `Modifier.underlayCutout` подложка ничего не рисует, например для подсказки
или онбординга. Вырез следует за элементом, когда тот движется или прокручивается. Затемнение,
размытие и фон самого окна там видны. Если один вырез стоит на нескольких элементах, вырезается
размещённый последним.

Системное размытие не умеет пропускать часть окна, поэтому подложка с вырезом работает через
`Snapshot` или `Fallback`.

## View

```kotlin
class FrostedDialogFragment : DialogFragment(R.layout.frosted_dialog) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        dialog?.window?.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        dialog?.window?.setDimAmount(0f)
        view.blurredUnderlay(
            blurRadius = 16f * resources.displayMetrics.density,
            tint = 0x4D000000,
            fallback = requireContext().getColor(R.color.surface),
        )
    }
}
```

Подложка становится фоном View, радиус задаётся в пикселях. Вызывайте `blurredUnderlay` на главном
потоке и на своей View, а не на `decorView` или шторке `BottomSheetDialog`. Outline и padding
старого фона сохраняются, так что `clipToOutline` скругляет углы подложки.

Вызов возвращает `ViewUnderlay`:

- `source` и `refresh()` работают как в Compose. `source` равен null, пока View не прикреплена к
  окну, а `onSourceChange` не срабатывает раньше, чем `blurredUnderlay` вернёт управление.
- `blurRadius`, `tint`, `fallback`, `liveSnapshot`, `noise`, `saturation` и `progress` можно менять в
  любой момент.
- `cornerRadius` в пикселях заменяет `shape`. Чтобы получить под ним `SystemBlur`, View-`Dialog`
  нужен ещё `overlayWindow = dialog.window`; окно, в котором этой View нет, игнорируется. У
  `PopupWindow` с `cornerRadius` всегда `Snapshot`.
- `onLuminanceChange` принимает слушатель [яркости подложки](#текст-поверх-подложки).
- `setEdge(width, refraction, blurRadius, dispersion)` с длинами в пикселях преломляет хост у края,
  `removeEdge()` это отключает.
- `setBorder(width, brightening)` с шириной в пикселях рисует светлый ободок, `removeBorder()` его
  убирает.
- `setCutout(target, cornerRadius)` вырезает view хоста, `setCutout(null)` убирает вырез.
- `remove()` возвращает старый фон. Другой фон тоже снимает подложку.

## Ограничения

- Вешайте модификатор один раз на окно. Без `shape` вешайте его на композабл во всё окно:
  `SystemBlur` размывает всё за окном, `Snapshot` только композабл. Окно Compose-`Dialog` по
  умолчанию не на весь экран; `DialogProperties` из первого сниппета делают его таким.
- Снимок всегда делается с окна активити, даже под диалогом, открытым поверх другого диалога, и
  яркость измеряется по нему же.
- У прозрачной активити нет хоста: без `SystemBlur` она рисует `fallback`.
- Оверлей внутри окна активити всегда рисует `fallback`. Для него нужна библиотека размытия внутри
  окна.
- `SurfaceView` в хосте оставляет в снимке дыру: его пиксели на отдельной поверхности. Ободок
  `border` поверх дыры или за краем окна хоста - серая линия.
- Хост с `FLAG_SECURE` снимается только в защищённое окно оверлея. Иначе оверлей рисует `fallback`,
  пока флаг не снимут. Compose-`Dialog` и `Popup` по умолчанию наследуют этот флаг.

## Совместимость

Каждая сборка сверяет публичный API с [`underlay/api/underlay.api`](underlay/api/underlay.api).
Патч-релизы его не ломают; до 1.0.0 минорный релиз может, и changelog об этом пишет. Новый
параметр у функции с `Dp` или `Color` меняет её манглированное JVM-имя и требует пересборки.
Новый `UnderlaySource` может появиться в любом релизе, поэтому `when` по нему нужна ветка `else`.

## Сэмпл

```bash
./gradlew :sample:installDebug
```

В нём по оверлею на каждый вид окна, над лентой, страницей текста или фотографией. Карточка в оверлее
показывает активный источник и яркость, меняет радиус и переключает `liveSnapshot`, `noise`,
`saturation`, `edge` и `border`; переключатель, который при активном источнике ничего не меняет,
недоступен. Фото Национального института рака США, общественное достояние.

## Документация

| Страница | Что в ней |
|----------|-----------|
| [Как это устроено](docs/how-it-works.ru.md) | Окна, системное размытие, снимок и математика размытия |
| [Как заблюрить фон за диалогом в Compose](docs/article-window-boundary.ru.md) | Статья о том, почему размытие кончается на краю окна |
| [Changelog](CHANGELOG.md) | Что изменилось в каждом релизе |

Как собрать проект и что проверить перед пул-реквестом, написано в
[CONTRIBUTING.md](CONTRIBUTING.md). Полезнее всего отчёт о том, какой источник выбрался на вашем
устройстве. Вклад покрывается [CLA](CLA.md).

## Лицензия

Apache 2.0, см. [LICENSE](LICENSE). Об уязвимостях пишите через [SECURITY.md](SECURITY.md).
