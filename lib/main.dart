import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart' show ValueListenable, ValueNotifier;
import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Minimalist home screen for a phone.
///
/// Deliberately text-only: no app icons, no wallpaper, no weather. A clock with
/// a battery ring, the date, a short list of favourites, phone and camera in the
/// bottom corners, and an alphabetical app list one swipe to the left.
///
/// Platform side lives in MainActivity.kt (MethodChannel `dev.ssrinivas/minimal`).

const MethodChannel _channel = MethodChannel('dev.ssrinivas/minimal');

const List<String> _dialerPackages = [
  'com.samsung.android.dialer',
  'com.google.android.dialer',
  'com.android.dialer',
  'com.oneplus.dialer',
];

const List<String> _cameraPackages = [
  'com.sec.android.app.camera',
  'com.google.android.GoogleCamera',
  'com.android.camera2',
  'com.android.camera',
];

/// The exact favourites, in the exact order, from the minimalist phone home
/// screen on this S24. One-time seed for `favorites_seed`.
const List<String> _seedFavorites = [
  'com.google.android.calendar',
  'com.whatsapp',
  'com.google.android.apps.maps',
  'com.google.android.gm',
  'com.spotify.music',
  'com.google.android.apps.bard',
  'com.anthropic.claude',
  'xyz.chatboxapp.chatbox',
];

const List<String> _defaultFavoriteCandidates = [
  'com.google.android.apps.messaging',
  'com.samsung.android.messaging',
  'com.android.chrome',
  'com.google.android.apps.maps',
  'com.sec.android.app.sbrowser',
  'com.google.android.calendar',
  'com.samsung.android.calendar',
];

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  // Start both platform round-trips before awaiting either one: the first
  // frame should wait for the slower call, not the sum of the two.
  // Hide the status bar: the launcher's own clock and battery bar replace it.
  // The navigation bar stays so gestures and buttons keep working.
  final prefsFuture = SharedPreferences.getInstance();
  final uiFuture = SystemChrome.setEnabledSystemUIMode(
    SystemUiMode.manual,
    overlays: [SystemUiOverlay.bottom],
  );
  final prefs = await prefsFuture;
  await uiFuture;
  runApp(MinimalApp(prefs: prefs));
}

/// Terminal palettes. green/amber/vt220 are the three monochrome phosphors
/// (P1/P3/P4 — the VT220 shipped all three); solarized is the modern 16-colour
/// terminal scheme (base03 background, base1 text).
class TerminalStyle {
  const TerminalStyle({
    required this.id,
    required this.label,
    required this.bg,
    required this.fg,
    required this.muted,
    required this.line,
    required this.surface,
    required this.accent,
    required this.font,
    required this.prompt,
    this.scale = 1.0,
    this.crt = false,
    this.uppercase = false,
    this.lowercase = false,
  });

  final String id;
  final String label;
  final Color bg;
  final Color fg;
  final Color muted;
  final Color line;
  final Color surface;

  /// Prompt glyph / highlight colour (Solarized blue, Ubuntu orange, …).
  final Color accent;

  /// Bundled typeface id (see pubspec `fonts`).
  final String font;

  /// Line prefix shown before each favourite and the app-list search row.
  final String prompt;

  /// Type scale, for fonts with different metrics (VT323 is narrow and small).
  final double scale;

  /// Draw faint CRT scanlines for the phosphor styles.
  final bool crt;

  /// Render app labels in caps, like a DOS directory listing.
  final bool uppercase;

  /// Render app labels in lower case, like an `ls` listing.
  final bool lowercase;

  static const green = TerminalStyle(
    id: 'green',
    label: 'green',
    bg: Color(0xFF000000),
    fg: Color(0xFF33FF33),
    muted: Color(0xFF1FAF1F),
    line: Color(0xFF1B4D1B),
    surface: Color(0xFF050805),
    accent: Color(0xFF33FF33),
    font: 'JetBrainsMono',
    prompt: '>',
    crt: true,
  );

  static const amber = TerminalStyle(
    id: 'amber',
    label: 'amber',
    bg: Color(0xFF000000),
    fg: Color(0xFFFFB000),
    muted: Color(0xFF9A6A00),
    line: Color(0xFF4A3300),
    surface: Color(0xFF0A0700),
    accent: Color(0xFFFFB000),
    font: 'IBMPlexMono',
    prompt: '»',
    crt: true,
  );

  static const dos = TerminalStyle(
    id: 'dos',
    label: 'dos',
    bg: Color(0xFF080808),
    fg: Color(0xFFE8E8E8),
    muted: Color(0xFF8A8A8A),
    line: Color(0xFF2A2A2A),
    surface: Color(0xFF050505),
    accent: Color(0xFFE8E8E8),
    font: 'VT323',
    prompt: '>',
    scale: 1.05,
    crt: true,
    uppercase: true,
  );

  static const solarized = TerminalStyle(
    id: 'solarized',
    label: 'solarized',
    bg: Color(0xFF002B36),
    fg: Color(0xFF93A1A1),
    muted: Color(0xFF586E75),
    line: Color(0xFF073642),
    surface: Color(0xFF002028),
    accent: Color(0xFF268BD2),
    font: 'JetBrainsMono',
    prompt: 'λ',
  );

  static const ubuntu = TerminalStyle(
    id: 'ubuntu',
    label: 'ubuntu',
    bg: Color(0xFF300A24),
    fg: Color(0xFFEEEEEC),
    muted: Color(0xFFB39AAB),
    line: Color(0xFF5E2750),
    surface: Color(0xFF1E0716),
    accent: Color(0xFFE95420),
    font: 'UbuntuMono',
    prompt: '\$',
    lowercase: true,
  );

  static const all = [green, amber, dos, solarized, ubuntu];

  static TerminalStyle byId(String? id) {
    // `vt220` was the pre-rename id of the DOS preset.
    final wanted = id == 'vt220' ? 'dos' : id;
    for (final style in all) {
      if (style.id == wanted) return style;
    }
    return green;
  }
}

class Palette {
  const Palette({required this.light, this.style = TerminalStyle.green});

  final bool light;
  final TerminalStyle style;

  Color get bg => light ? const Color(0xFFF4F2ED) : style.bg;
  Color get fg => light ? const Color(0xFF121211) : style.fg;
  Color get muted => light ? const Color(0xFF8C877D) : style.muted;
  Color get line => light ? const Color(0xFFDCD7CD) : style.line;
  Color get surface => light ? const Color(0xFFFBFAF7) : style.surface;

  /// Accent for prompts, arrows and the charging bolt. Falls back to the palette
  /// foreground in light mode (otherwise a white DOS accent vanishes on cream).
  Color get accent => light ? const Color(0xFF121211) : style.accent;

  /// Softer secondary colour for the header date and battery.
  Color get headerMuted =>
      light ? muted : Color.alphaBlend(fg.withValues(alpha: 0.35), muted);

  /// Type size for the active style's font metrics.
  double scaled(double size) => light ? size : size * style.scale;

  /// Style-aware label rendering (DOS uppercase, Ubuntu lowercase).
  String label(String value) {
    if (light) return value;
    if (style.uppercase) return value.toUpperCase();
    if (style.lowercase) return value.toLowerCase();
    return value;
  }
}

class MinimalApp extends StatefulWidget {
  const MinimalApp({super.key, required this.prefs});

  final SharedPreferences prefs;

  @override
  State<MinimalApp> createState() => _MinimalAppState();
}

class _MinimalAppState extends State<MinimalApp> {
  late bool _light;
  late TerminalStyle _style;

  Palette get _palette => Palette(light: _light, style: _style);

  @override
  void initState() {
    super.initState();
    _light = widget.prefs.getBool('light') ?? false;
    _style = TerminalStyle.byId(widget.prefs.getString('terminal_style'));
  }

  void _selectStyle(String id) {
    final paper = id == 'paper';
    final style = paper ? _style : TerminalStyle.byId(id);
    widget.prefs.setBool('light', paper);
    widget.prefs.setString('terminal_style', style.id);
    setState(() {
      _light = paper;
      _style = style;
    });
  }

  @override
  Widget build(BuildContext context) {
    final brightness = _light ? Brightness.light : Brightness.dark;
    final palette = _palette;
    // Avoid ColorScheme.fromSeed: the app paints every surface itself, and the
    // HCT palette computation is pure startup/theme-switch cost here.
    final colorScheme = brightness == Brightness.light
        ? ColorScheme.light(
            primary: palette.fg,
            onPrimary: palette.bg,
            secondary: palette.accent,
            onSecondary: palette.bg,
            surface: palette.surface,
            onSurface: palette.fg,
          )
        : ColorScheme.dark(
            primary: palette.fg,
            onPrimary: palette.bg,
            secondary: palette.accent,
            onSecondary: palette.bg,
            surface: palette.surface,
            onSurface: palette.fg,
          );
    return MaterialApp(
      title: 'srj terminal phone',
      debugShowCheckedModeBanner: false,
      theme: ThemeData(
        useMaterial3: true,
        brightness: brightness,
        scaffoldBackgroundColor: palette.bg,
        colorScheme: colorScheme,
        fontFamily: _light ? 'JetBrainsMono' : _style.font,
        splashFactory: NoSplash.splashFactory,
        highlightColor: Colors.transparent,
        textSelectionTheme: TextSelectionThemeData(
          cursorColor: palette.fg,
          selectionColor: palette.fg.withValues(alpha: 0.20),
          selectionHandleColor: palette.fg,
        ),
      ),
      builder: (context, child) {
        final media = MediaQuery.of(context);
        final content = MediaQuery(
          data: media.copyWith(
            textScaler: media.textScaler.clamp(maxScaleFactor: 1.25),
          ),
          child: child ?? const SizedBox.shrink(),
        );
        if (_light || !_style.crt) return content;
        return Stack(
          children: [
            content,
            const Positioned.fill(
              child: IgnorePointer(child: CustomPaint(painter: _Scanlines())),
            ),
          ],
        );
      },
      home: Launcher(
        palette: palette,
        prefs: widget.prefs,
        styleId: _light ? 'paper' : _style.id,
        onStyleSelected: _selectStyle,
      ),
    );
  }
}

/// Faint horizontal scanlines, only used by the phosphor styles.
class _Scanlines extends CustomPainter {
  const _Scanlines();

  static final Paint _paint = Paint()..color = const Color(0x18000000);
  static Size? _pathSize;
  static Path? _path;

  @override
  void paint(Canvas canvas, Size size) {
    if (_pathSize != size) {
      final path = Path();
      for (double y = 0; y < size.height; y += 3) {
        path.addRect(Rect.fromLTWH(0, y, size.width, 1));
      }
      _pathSize = size;
      _path = path;
    }
    // One retained path instead of rebuilding 260 rects on every repaint.
    canvas.drawPath(_path!, _paint);
  }

  @override
  bool shouldRepaint(covariant CustomPainter oldDelegate) => false;
}

class AppEntry {
  AppEntry({required this.package, required this.label})
    : search = label.toLowerCase();

  final String package;
  final String label;

  /// Lower-cased label, computed once for sorting and live search.
  final String search;
}

class Launcher extends StatefulWidget {
  const Launcher({
    super.key,
    required this.palette,
    required this.prefs,
    required this.styleId,
    required this.onStyleSelected,
  });

  final Palette palette;
  final SharedPreferences prefs;
  final String styleId;
  final ValueChanged<String> onStyleSelected;

  @override
  State<Launcher> createState() => _LauncherState();
}

class _LauncherState extends State<Launcher> with WidgetsBindingObserver {
  final PageController _pages = PageController();
  final GlobalKey<_AppsPageState> _appsKey = GlobalKey();
  final ValueNotifier<int> _selected = ValueNotifier<int>(0);

  List<AppEntry> _apps = const [];
  Map<String, AppEntry> _appByPackage = const {};
  List<_Favorite> _favoriteRows = const [];
  List<String> _favorites = const [];
  int _page = 0;
  bool _loaded = false;
  bool _reloading = false;
  int _lastLoadMs = 0;
  late final Map<String, String> _labelOverrides;

  Palette get p => widget.palette;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _favorites = widget.prefs.getStringList('favorites') ?? const [];
    _labelOverrides = _loadLabelOverrides();
    // Let the header/pad paint before the package query and list parsing land.
    WidgetsBinding.instance.addPostFrameCallback((_) {
      unawaited(_reload(force: true));
    });
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _selected.dispose();
    _pages.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      // Some OEM system UI re-shows the status bar after a resume.
      unawaited(
        SystemChrome.setEnabledSystemUIMode(
          SystemUiMode.manual,
          overlays: [SystemUiOverlay.bottom],
        ),
      );
      // Do not make the first resumed frame wait on a package query.
      WidgetsBinding.instance.addPostFrameCallback((_) {
        unawaited(_reload());
      });
      if (_page != 0) {
        _resetAppsSearch();
        _pages.jumpToPage(0);
      }
    }
  }

  /// Leaving screen 2 drops the filter and the keyboard, so coming back always
  /// starts from the full list instead of a stale search.
  void _resetAppsSearch() => _appsKey.currentState?.resetSearch();

  void _goToPage(int index) {
    if (_page == index) return;
    if (index == 0) _resetAppsSearch();
    _pages.animateToPage(
      index,
      duration: const Duration(milliseconds: 220),
      curve: Curves.easeOut,
    );
  }

  void _moveSelection(int delta) {
    final count = _favoriteRows.length;
    if (count == 0) return;
    final next = (_selected.value + delta) % count;
    _selected.value = next < 0 ? next + count : next;
  }

  void _enterSelection() {
    if (_favoriteRows.isEmpty) return;
    final index = _selected.value.clamp(0, _favoriteRows.length - 1);
    _launch(_favoriteRows[index].package);
  }

  Future<void> _reload({bool force = false}) async {
    // A package query across ~170 apps is not free; don't redo it every time the
    // launcher is resumed a few seconds after leaving.
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    if (_reloading || (!force && nowMs - _lastLoadMs < 15000)) return;
    _reloading = true;
    try {
      final raw = await _channel.invokeMethod<List<Object?>>('getApps');
      final overrides = _labelOverrides;
      final apps = <AppEntry>[];
      for (final item in raw ?? const <Object?>[]) {
        if (item is! Map) continue;
        final package = item['package'] as String?;
        final label = item['label'] as String?;
        if (package == null || label == null) continue;
        apps.add(
          AppEntry(package: package, label: overrides[package] ?? label),
        );
      }
      apps.sort((a, b) {
        final byLabel = a.search.compareTo(b.search);
        return byLabel != 0 ? byLabel : a.package.compareTo(b.package);
      });
      // Two packages can share a label (Google and Samsung Messages both show
      // as "Messages"). A text list cannot tell them apart, so keep one; the
      // tie-break is the package name, which is stable across queries.
      final unique = <AppEntry>[];
      final seenLabels = <String>{};
      for (final app in apps) {
        if (seenLabels.add(app.label)) unique.add(app);
      }
      // Drop stored favourites whose package is gone or now hidden by the
      // label dedupe, so the count in settings matches what is on screen.
      final byPackage = {for (final app in unique) app.package: app};
      final seenFavoriteLabels = <String>{};
      final cleanedFavorites = <String>[];
      for (final package in _favorites) {
        final app = byPackage[package];
        if (app == null) continue;
        if (!seenFavoriteLabels.add(app.label)) continue;
        cleanedFavorites.add(package);
      }
      final seeded = <String>[];
      for (final package in _seedFavorites) {
        if (byPackage.containsKey(package)) seeded.add(package);
      }
      final seedVersion = widget.prefs.getInt('favorites_seed') ?? 0;
      final nextFavorites = (seedVersion < 2 && seeded.isNotEmpty)
          ? seeded
          : (cleanedFavorites.isEmpty
                ? _defaultFavorites(unique)
                : cleanedFavorites);
      final favoriteRows = _rowsFor(byPackage, nextFavorites);
      final appsChanged = !_sameApps(unique, _apps);
      final favoritesChanged = !_sameStrings(nextFavorites, _favorites);
      _lastLoadMs = DateTime.now().millisecondsSinceEpoch;
      if (!mounted) return;
      if (appsChanged || favoritesChanged || !_loaded) {
        setState(() {
          _apps = unique;
          _appByPackage = byPackage;
          _favorites = nextFavorites;
          _favoriteRows = favoriteRows;
          _loaded = true;
        });
        _selected.value = favoriteRows.isEmpty
            ? 0
            : _selected.value.clamp(0, favoriteRows.length - 1);
      }
      if (favoritesChanged) {
        widget.prefs.setStringList('favorites', nextFavorites);
      }
      if (seedVersion < 2) widget.prefs.setInt('favorites_seed', 2);
    } on PlatformException {
      if (!mounted) return;
      setState(() => _loaded = true);
    } finally {
      _reloading = false;
    }
  }

  /// Favourite rows for [favorites], in the same order, deduped by label.
  ///
  /// Cached because the cursor moves through this list far more often than the
  /// app list changes; rebuilding the rows on every keypress was pure garbage.
  List<_Favorite> _rowsFor(
    Map<String, AppEntry> byPackage,
    List<String> favorites,
  ) {
    final rows = <_Favorite>[];
    final seenLabels = <String>{};
    for (final package in favorites) {
      final app = byPackage[package];
      if (app == null) continue;
      if (!seenLabels.add(app.label)) continue;
      rows.add(_Favorite(label: app.label, package: package));
    }
    return rows;
  }

  bool _sameApps(List<AppEntry> a, List<AppEntry> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i].package != b[i].package || a[i].label != b[i].label) {
        return false;
      }
    }
    return true;
  }

  bool _sameStrings(List<String> a, List<String> b) {
    if (a.length != b.length) return false;
    for (var i = 0; i < a.length; i++) {
      if (a[i] != b[i]) return false;
    }
    return true;
  }

  Map<String, String> _loadLabelOverrides() {
    final raw = widget.prefs.getString('label_overrides');
    if (raw != null) {
      try {
        final decoded = jsonDecode(raw);
        if (decoded is Map) {
          return {
            for (final entry in decoded.entries)
              entry.key.toString(): entry.value.toString(),
          };
        }
      } catch (_) {
        // Fall through to the seed below.
      }
    }
    // The reference theme renames Chatbox to CloudAI; mirror that until there
    // is a rename UI.
    const seeded = {'xyz.chatboxapp.chatbox': 'CloudAI'};
    widget.prefs.setString('label_overrides', jsonEncode(seeded));
    return seeded;
  }

  List<String> _defaultFavorites(List<AppEntry> apps) {
    final labelByPackage = {for (final app in apps) app.package: app.label};
    final labels = <String>{};
    final picks = <String>[];
    for (final candidate in _defaultFavoriteCandidates) {
      if (picks.length >= 4) break;
      final label = labelByPackage[candidate];
      if (label == null) continue;
      if (!labels.add(label)) continue;
      picks.add(candidate);
    }
    for (final app in apps) {
      if (picks.length >= 3) break;
      if (_dialerPackages.contains(app.package)) continue;
      if (_cameraPackages.contains(app.package)) continue;
      if (!labels.add(app.label)) continue;
      picks.add(app.package);
    }
    return picks;
  }

  AppEntry? _firstMatch(List<String> preferred) {
    for (final package in preferred) {
      final app = _appByPackage[package];
      if (app != null) return app;
    }
    return null;
  }

  Future<void> _launch(String package) async {
    try {
      await _channel.invokeMethod<bool>('launch', {'package': package});
    } on PlatformException {
      // Nothing useful to show; the launcher stays put.
    }
  }

  Future<void> _openSettings() async {
    await showModalBottomSheet<void>(
      context: context,
      backgroundColor: p.surface,
      showDragHandle: false,
      isScrollControlled: true,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(4)),
      ),
      builder: (context) => SettingsSheet(
        palette: p,
        styleId: widget.styleId,
        favorites: _favorites,
        onEditFavorites: _editFavorites,
        onStyleSelected: widget.onStyleSelected,
        onSetWallpaper: _setTerminalWallpaper,
        onOpenHomeSettings: () =>
            _channel.invokeMethod<bool>('openHomeSettings'),
      ),
    );
  }

  Future<void> _setTerminalWallpaper() async {
    try {
      await _channel.invokeMethod<bool>('setTerminalWallpaper', {
        'bg': p.bg.toARGB32(),
        'scanlines': p.style.crt,
      });
    } on PlatformException {
      // Nothing sensible to show; the system wallpaper simply stays as it was.
    }
  }

  Future<void> _editFavorites() async {
    final result = await Navigator.of(context).push<List<String>>(
      MaterialPageRoute(
        builder: (context) =>
            FavoritesEditor(palette: p, apps: _apps, selected: _favorites),
      ),
    );
    if (result == null || !mounted) return;
    final rows = _rowsFor(_appByPackage, result);
    setState(() {
      _favorites = result;
      _favoriteRows = rows;
    });
    _selected.value = rows.isEmpty
        ? 0
        : _selected.value.clamp(0, rows.length - 1);
    widget.prefs.setStringList('favorites', result);
  }

  // ------------------------------------------------------------------ ui ---

  @override
  Widget build(BuildContext context) {
    final overlay = p.light
        ? SystemUiOverlayStyle.dark.copyWith(
            statusBarColor: Colors.transparent,
            systemNavigationBarColor: p.bg,
            systemNavigationBarDividerColor: p.bg,
            systemNavigationBarContrastEnforced: false,
            systemNavigationBarIconBrightness: Brightness.dark,
          )
        : SystemUiOverlayStyle.light.copyWith(
            statusBarColor: Colors.transparent,
            systemNavigationBarColor: p.bg,
            systemNavigationBarDividerColor: p.bg,
            systemNavigationBarContrastEnforced: false,
            systemNavigationBarIconBrightness: Brightness.light,
          );

    final dialer = _firstMatch(_dialerPackages);
    final camera = _firstMatch(_cameraPackages);
    final favorites = _favoriteRows;

    return AnnotatedRegion<SystemUiOverlayStyle>(
      value: overlay,
      child: PopScope(
        canPop: false,
        onPopInvokedWithResult: (didPop, _) {
          if (didPop) return;
          if (_page != 0) {
            _resetAppsSearch();
            _pages.jumpToPage(0);
          }
        },
        child: Scaffold(
          backgroundColor: p.bg,
          resizeToAvoidBottomInset: false,
          body: PageView(
            controller: _pages,
            physics: const NeverScrollableScrollPhysics(),
            onPageChanged: (index) => setState(() => _page = index),
            children: [
              _HomePage(
                palette: p,
                favorites: favorites,
                selected: _selected,
                onUp: () => _moveSelection(-1),
                onDown: () => _moveSelection(1),
                onEnter: _enterSelection,
                onRight: () => _goToPage(1),
                onSettings: _openSettings,
                onPhone: dialer == null
                    ? () => _goToPage(1)
                    : () => _launch(dialer.package),
                onCamera: camera == null
                    ? () => _goToPage(1)
                    : () => _launch(camera.package),
              ),
              _AppsPage(
                key: _appsKey,
                palette: p,
                apps: _apps,
                loaded: _loaded,
                active: _page == 1,
                onLaunch: _launch,
                onSettings: _openSettings,
                onLeft: () => _goToPage(0),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Favorite {
  const _Favorite({required this.label, required this.package});

  final String label;
  final String package;
}

// ------------------------------------------------------------------ pages ---

class _HomePage extends StatelessWidget {
  const _HomePage({
    required this.palette,
    required this.favorites,
    required this.selected,
    required this.onUp,
    required this.onDown,
    required this.onEnter,
    required this.onRight,
    required this.onSettings,
    required this.onPhone,
    required this.onCamera,
  });

  final Palette palette;
  final List<_Favorite> favorites;
  final ValueListenable<int> selected;
  final VoidCallback onUp;
  final VoidCallback onDown;
  final VoidCallback onEnter;
  final VoidCallback onRight;
  final VoidCallback onSettings;
  final VoidCallback onPhone;
  final VoidCallback onCamera;

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: GestureDetector(
        behavior: HitTestBehavior.opaque,
        onLongPress: onSettings,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 0, 16, 8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const SizedBox(height: 56),
              Center(
                // The clock ticks every second. A repaint boundary keeps that
                // tick out of the card, pad and bottom keys.
                child: RepaintBoundary(
                  child: _TerminalHeader(palette: palette),
                ),
              ),
              Expanded(
                child: LayoutBuilder(
                  builder: (context, constraints) {
                    // Centre the card + pad between the battery header and the
                    // phone/camera row so the top and bottom gaps match.
                    return Align(
                      alignment: Alignment.center,
                      child: Row(
                        // Centre the pad against the card, not its bottom edge.
                        crossAxisAlignment: CrossAxisAlignment.center,
                        children: [
                          Expanded(
                            child: _FavoriteCard(
                              palette: palette,
                              favorites: favorites,
                              selected: selected,
                              maxHeight: constraints.maxHeight,
                            ),
                          ),
                          const SizedBox(width: 12),
                          _NavPad(
                            palette: palette,
                            onUp: onUp,
                            onEnter: onEnter,
                            onDown: onDown,
                            onRight: onRight,
                            keyWidth: _homeKeyWidth,
                            keyHeight: _homeKeyHeight,
                            iconSize: 26,
                            gap: _homeKeyGap,
                            pageGap: _homePageGap,
                            boxPageKey: true,
                            bottomPad: 0,
                            emphasizeEnter: true,
                          ),
                        ],
                      ),
                    );
                  },
                ),
              ),
              Row(
                mainAxisAlignment: MainAxisAlignment.spaceBetween,
                children: [
                  _TerminalAction(
                    palette: palette,
                    label: 'phone',
                    glyph: _ActionGlyph.phone,
                    width: 150,
                    height: 60,
                    onTap: onPhone,
                  ),
                  _TerminalAction(
                    palette: palette,
                    label: 'camera',
                    glyph: _ActionGlyph.camera,
                    width: 150,
                    height: 60,
                    onTap: onCamera,
                  ),
                ],
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }
}

/// Terminal header: 24-hour clock (hh:mm), date, and a battery meter.
///
/// Self-contained: owns its 1 s clock and 5 s battery poll, and stops both when
/// the app is not resumed, so the rest of the launcher never rebuilds per tick.
class _TerminalHeader extends StatefulWidget {
  const _TerminalHeader({required this.palette});

  final Palette palette;

  @override
  State<_TerminalHeader> createState() => _TerminalHeaderState();
}

class _TerminalHeaderState extends State<_TerminalHeader>
    with WidgetsBindingObserver {
  // Split the header into three independent value notifiers. A clock tick then
  // rebuilds one Text, not the date and battery row as well.
  final ValueNotifier<String> _time = ValueNotifier<String>('');
  final ValueNotifier<String> _date = ValueNotifier<String>('');
  final ValueNotifier<({int level, bool charging})> _battery =
      ValueNotifier<({int level, bool charging})>((level: 0, charging: false));

  late TextStyle _timeStyle;
  late TextStyle _smallStyle;

  Timer? _timer;
  int _ticks = 0;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _cacheStyles();
    final now = DateTime.now();
    _time.value = _formatTime(now);
    _date.value = _formatDate(now);
    unawaited(_refreshBattery());
    _startTimer();
  }

  @override
  void didUpdateWidget(covariant _TerminalHeader oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.palette, widget.palette)) _cacheStyles();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _stopTimer();
    _time.dispose();
    _date.dispose();
    _battery.dispose();
    super.dispose();
  }

  /// TextStyle objects depend only on the palette; reuse them across ticks.
  void _cacheStyles() {
    final p = widget.palette;
    _timeStyle = TextStyle(
      color: p.fg,
      fontSize: p.scaled(56),
      fontWeight: FontWeight.w700,
      letterSpacing: 0,
      height: 1.1,
    );
    _smallStyle = TextStyle(
      color: p.headerMuted,
      fontSize: p.scaled(14),
      height: 1.25,
    );
  }

  void _startTimer() {
    _timer ??= Timer.periodic(const Duration(seconds: 1), (_) => _tick());
  }

  void _stopTimer() {
    _timer?.cancel();
    _timer = null;
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) {
      _startTimer();
      _tick(forceBattery: true);
    } else {
      _stopTimer();
    }
  }

  void _tick({bool forceBattery = false}) {
    if (!mounted) return;
    final now = DateTime.now();
    _time.value = _formatTime(now);
    final date = _formatDate(now);
    if (date != _date.value) _date.value = date;
    if (forceBattery || ++_ticks % 5 == 0) unawaited(_refreshBattery());
  }

  Future<void> _refreshBattery() async {
    try {
      final status = await _channel.invokeMethod<Map<Object?, Object?>>(
        'batteryStatus',
      );
      final level = status?['level'] as int?;
      if (level == null || !mounted) return;
      final reading = (
        level: level.clamp(0, 100).toInt(),
        charging: status?['charging'] as bool? ?? _battery.value.charging,
      );
      if (reading != _battery.value) _battery.value = reading;
    } on PlatformException {
      // Battery is cosmetic; leave the last known value.
    }
  }

  static String _formatTime(DateTime now) {
    String two(int value) => value.toString().padLeft(2, '0');
    return '${two(now.hour)}:${two(now.minute)}';
  }

  static String _formatDate(DateTime now) {
    const weekdays = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'];
    const months = [
      'Jan',
      'Feb',
      'Mar',
      'Apr',
      'May',
      'Jun',
      'Jul',
      'Aug',
      'Sep',
      'Oct',
      'Nov',
      'Dec',
    ];
    String two(int value) => value.toString().padLeft(2, '0');
    return '${weekdays[now.weekday - 1]} ${two(now.day)} '
        '${months[now.month - 1]} ${now.year}';
  }

  @override
  Widget build(BuildContext context) {
    final palette = widget.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        ValueListenableBuilder<String>(
          valueListenable: _time,
          builder: (context, value, _) => Text(value, style: _timeStyle),
        ),
        const SizedBox(height: 4),
        ValueListenableBuilder<String>(
          valueListenable: _date,
          builder: (context, value, _) => Text(value, style: _smallStyle),
        ),
        const SizedBox(height: 8),
        ValueListenableBuilder<({int level, bool charging})>(
          valueListenable: _battery,
          builder: (context, reading, _) => _BatteryMeter(
            palette: palette,
            level: reading.level,
            charging: reading.charging,
            textStyle: _smallStyle,
          ),
        ),
      ],
    );
  }
}

/// Label-free battery bar: bracket glyphs, ten cells, optional charging bolt.
class _BatteryMeter extends StatelessWidget {
  const _BatteryMeter({
    required this.palette,
    required this.level,
    required this.charging,
    required this.textStyle,
  });

  final Palette palette;
  final int level;
  final bool charging;
  final TextStyle textStyle;

  @override
  Widget build(BuildContext context) {
    final filled = (level.clamp(0, 100) / 10).round().clamp(0, 10);
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        Text('[', style: textStyle),
        for (var i = 0; i < 10; i++)
          Container(
            width: palette.scaled(7),
            height: palette.scaled(12),
            margin: EdgeInsets.only(right: palette.scaled(1.5)),
            color: i < filled
                ? palette.fg
                : palette.muted.withValues(alpha: 0.30),
          ),
        Text(']', style: textStyle),
        Text(' ${level.clamp(0, 100)}%', style: textStyle),
        if (charging)
          Padding(
            padding: EdgeInsets.only(left: palette.scaled(7)),
            child: CustomPaint(
              size: const Size(10, 16),
              painter: _BoltPainter(color: palette.accent),
            ),
          ),
      ],
    );
  }
}

enum _ActionGlyph { phone, camera, settings }

const Map<int, AssetImage> _padAssets = {
  1: AssetImage('assets/icons/arrow_up.png'),
  2: AssetImage('assets/icons/arrow_right.png'),
  3: AssetImage('assets/icons/arrow_down.png'),
  4: AssetImage('assets/icons/arrow_left.png'),
  5: AssetImage('assets/icons/enter.png'),
};

const Map<_ActionGlyph, AssetImage> _glyphAssets = {
  _ActionGlyph.phone: AssetImage('assets/icons/phone.png'),
  _ActionGlyph.camera: AssetImage('assets/icons/camera.png'),
  _ActionGlyph.settings: AssetImage('assets/icons/settings.png'),
};

/// The shared keycap shell: a single rounded frame on a faint foreground wash,
/// brightening on press. [emphasized] is used by the enter key.
class _KeySurface extends StatelessWidget {
  const _KeySurface({
    required this.palette,
    required this.pressed,
    required this.width,
    required this.height,
    required this.child,
    this.emphasized = false,
  });

  final Palette palette;
  final bool pressed;
  final double width;
  final double height;
  final Widget child;
  final bool emphasized;

  @override
  Widget build(BuildContext context) {
    final p = palette;
    return Container(
      width: width,
      height: height,
      alignment: Alignment.center,
      decoration: BoxDecoration(
        color: p.fg.withValues(alpha: pressed ? 0.14 : 0.06),
        border: Border.all(
          color: emphasized ? p.accent : p.muted.withValues(alpha: 0.55),
          width: 1,
        ),
        borderRadius: BorderRadius.circular(8),
      ),
      child: child,
    );
  }
}

class _TerminalAction extends StatefulWidget {
  const _TerminalAction({
    required this.palette,
    required this.label,
    required this.onTap,
    this.glyph,
    this.width = 118,
    this.height = 52,
  });

  final Palette palette;
  final String label;
  final VoidCallback onTap;
  final _ActionGlyph? glyph;
  final double width;
  final double height;

  @override
  State<_TerminalAction> createState() => _TerminalActionState();
}

class _TerminalActionState extends State<_TerminalAction> {
  bool _pressed = false;

  void _set(bool value) {
    if (_pressed == value) return;
    setState(() => _pressed = value);
  }

  @override
  Widget build(BuildContext context) {
    final p = widget.palette;
    final content = widget.glyph == null
        ? Text(
            p.label(widget.label),
            style: TextStyle(
              color: p.fg,
              fontSize: p.scaled(15),
              letterSpacing: 0.5,
              height: 1.2,
            ),
          )
        : Image(
            image: _glyphAssets[widget.glyph]!,
            width: 24,
            height: 24,
            color: p.accent,
            colorBlendMode: BlendMode.srcIn,
            filterQuality: FilterQuality.low,
            excludeFromSemantics: true,
          );
    final button = GestureDetector(
      onTap: () {
        HapticFeedback.lightImpact();
        widget.onTap();
      },
      // A held action must not fall through to the page's long-press settings.
      onLongPress: () {},
      child: Listener(
        behavior: HitTestBehavior.opaque,
        onPointerDown: (_) => _set(true),
        onPointerUp: (_) => _set(false),
        onPointerCancel: (_) => _set(false),
        child: _KeySurface(
          palette: p,
          pressed: _pressed,
          width: widget.width,
          height: widget.height,
          child: content,
        ),
      ),
    );
    if (widget.glyph == null) return button;
    return Semantics(button: true, label: widget.label, child: button);
  }
}

const double _favoriteFontSize = 16;
const double _favoriteLineHeight = 1.6;
const double _homeKeyWidth = 62;
const double _homeKeyHeight = 60;
const double _homeKeyGap = 12;
const double _homePageGap = 20;
// Four keys plus the three gaps between them.
const double _homePadHeight =
    _homeKeyHeight * 4 + _homeKeyGap * 2 + _homePageGap;
const double _cardPadTop = 14;
const double _cardPadBottom = 12;
const double _cardPadX = 18;

TextStyle _cardStyle(Palette p, Color color, {bool bold = false}) => TextStyle(
  color: color,
  fontSize: p.scaled(_favoriteFontSize),
  height: _favoriteLineHeight,
  fontWeight: bold ? FontWeight.w700 : FontWeight.w400,
);

/// The boxed terminal panel. It shows at most [_maxVisibleFavorites] rows; the
/// rest are reachable by scrolling (touch or the pad).
class _FavoriteCard extends StatefulWidget {
  const _FavoriteCard({
    required this.palette,
    required this.favorites,
    required this.selected,
    required this.maxHeight,
  });

  final Palette palette;
  final List<_Favorite> favorites;
  final ValueListenable<int> selected;
  final double maxHeight;

  @override
  State<_FavoriteCard> createState() => _FavoriteCardState();
}

class _FavoriteCardState extends State<_FavoriteCard> {
  final Map<int, GlobalKey> _rowKeys = {};
  int _lastIndex = 0;

  @override
  void initState() {
    super.initState();
    _lastIndex = widget.selected.value;
    widget.selected.addListener(_onSelected);
    // Returning to a selection below the fold should scroll it into view once
    // the first frame has built the row keys. For visible rows this is a no-op.
    if (_lastIndex > 0) _scheduleReveal(_lastIndex, down: true);
  }

  @override
  void didUpdateWidget(covariant _FavoriteCard oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (!identical(oldWidget.selected, widget.selected)) {
      oldWidget.selected.removeListener(_onSelected);
      _lastIndex = widget.selected.value;
      widget.selected.addListener(_onSelected);
    }
  }

  @override
  void dispose() {
    widget.selected.removeListener(_onSelected);
    super.dispose();
  }

  void _onSelected() {
    final index = widget.selected.value;
    if (index == _lastIndex) return;
    final down = index > _lastIndex;
    _lastIndex = index;
    _scheduleReveal(index, down: down);
  }

  void _scheduleReveal(int index, {required bool down}) {
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final context = _rowKeys[index]?.currentContext;
      final renderObject = context?.findRenderObject();
      final scrollable = context == null ? null : Scrollable.maybeOf(context);
      if (renderObject == null || scrollable == null) return;
      // keepVisible… only scrolls when the row is actually outside the card.
      scrollable.position.ensureVisible(
        renderObject,
        alignmentPolicy: down
            ? ScrollPositionAlignmentPolicy.keepVisibleAtEnd
            : ScrollPositionAlignmentPolicy.keepVisibleAtStart,
        duration: const Duration(milliseconds: 140),
        curve: Curves.easeOut,
      );
    });
  }

  GlobalKey _rowKey(int index) =>
      _rowKeys.putIfAbsent(index, () => GlobalKey());

  @override
  Widget build(BuildContext context) {
    final p = widget.palette;
    final cardHeight = widget.maxHeight < _homePadHeight
        ? widget.maxHeight
        : _homePadHeight;
    final viewportHeight = (cardHeight - _cardPadTop - _cardPadBottom - 2)
        .clamp(0.0, double.infinity);
    return SizedBox(
      height: cardHeight,
      child: Container(
        decoration: BoxDecoration(
          color: p.surface,
          border: Border.all(color: p.line, width: 1),
          borderRadius: BorderRadius.circular(10),
        ),
        clipBehavior: Clip.antiAlias,
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            const SizedBox(height: _cardPadTop),
            SizedBox(
              height: viewportHeight,
              child: SingleChildScrollView(
                // Touch scrolling is disabled inside the drawer; the pad
                // reveals rows with ensureVisible as the selection moves.
                physics: const NeverScrollableScrollPhysics(),
                padding: const EdgeInsets.symmetric(horizontal: _cardPadX),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    ValueListenableBuilder<int>(
                      valueListenable: widget.selected,
                      builder: (context, rawIndex, _) {
                        final index = widget.favorites.isEmpty
                            ? 0
                            : rawIndex.clamp(0, widget.favorites.length - 1);
                        return Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          mainAxisSize: MainAxisSize.min,
                          children: [
                            for (var i = 0; i < widget.favorites.length; i++)
                              _FavoriteRow(
                                key: _rowKey(i),
                                palette: p,
                                label: widget.favorites[i].label,
                                selected: i == index,
                              ),
                          ],
                        );
                      },
                    ),
                  ],
                ),
              ),
            ),
            const SizedBox(height: _cardPadBottom),
          ],
        ),
      ),
    );
  }
}

/// One favourite line: `> app` with a block cursor when selected, otherwise
/// a leading space and the app label.
class _FavoriteRow extends StatelessWidget {
  const _FavoriteRow({
    super.key,
    required this.palette,
    required this.label,
    required this.selected,
  });

  final Palette palette;
  final String label;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    final p = palette;
    final style = _cardStyle(p, selected ? p.accent : p.fg, bold: selected);
    return Row(
      mainAxisSize: MainAxisSize.min,
      crossAxisAlignment: CrossAxisAlignment.center,
      children: [
        Text(selected ? '> ' : '  ', style: style),
        Flexible(
          child: Text(
            p.label(label),
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: style,
          ),
        ),
        if (selected) _BlinkingCursor(color: p.accent),
      ],
    );
  }
}

/// A 1 Hz block cursor. Isolated in a RepaintBoundary so a blink only repaints
/// the cursor, not the card. The timer stops while the app is paused.
class _BlinkingCursor extends StatefulWidget {
  const _BlinkingCursor({required this.color, this.active = true});

  final Color color;

  /// When false the timer is stopped (the owning screen is offstage).
  final bool active;

  @override
  State<_BlinkingCursor> createState() => _BlinkingCursorState();
}

class _BlinkingCursorState extends State<_BlinkingCursor>
    with WidgetsBindingObserver {
  Timer? _timer;
  bool _on = true;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    if (widget.active) _start();
  }

  @override
  void didUpdateWidget(covariant _BlinkingCursor oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.active == widget.active) return;
    if (widget.active) {
      _start();
    } else {
      _stop();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _stop();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed && widget.active) {
      _start();
    } else {
      _stop();
    }
  }

  void _start() {
    if (!widget.active) return;
    _timer ??= Timer.periodic(const Duration(seconds: 1), (_) {
      if (mounted) setState(() => _on = !_on);
    });
  }

  void _stop() {
    _timer?.cancel();
    _timer = null;
  }

  @override
  Widget build(BuildContext context) {
    final height = MediaQuery.textScalerOf(context).scale(18);
    return RepaintBoundary(
      child: Opacity(
        opacity: _on ? 1 : 0,
        child: Container(
          width: 8,
          height: height,
          margin: const EdgeInsets.only(left: 2),
          color: widget.color,
        ),
      ),
    );
  }
}

/// A lightning bolt, drawn rather than typed because none of the bundled
/// terminal fonts carry U+26A1.
class _BoltPainter extends CustomPainter {
  const _BoltPainter({required this.color});

  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final w = size.width;
    final h = size.height;
    final path = Path()
      ..moveTo(w * 0.58, 0)
      ..lineTo(0, h * 0.58)
      ..lineTo(w * 0.42, h * 0.58)
      ..lineTo(w * 0.30, h)
      ..lineTo(w, h * 0.40)
      ..lineTo(w * 0.55, h * 0.40)
      ..close();
    canvas.drawPath(path, Paint()..color = color);
  }

  @override
  bool shouldRepaint(_BoltPainter old) => old.color != color;
}

/// The control column: up, enter, down, then an optional left/right page key.
class _NavPad extends StatelessWidget {
  const _NavPad({
    required this.palette,
    required this.onUp,
    required this.onEnter,
    required this.onDown,
    this.onLeft,
    this.onRight,
    this.keyWidth = 74,
    this.keyHeight = 56,
    this.iconSize = 24,
    this.gap = 8,
    this.pageGap = 48,
    this.boxPageKey = false,
    this.bottomPad = 48,
    this.emphasizeEnter = false,
  });

  final Palette palette;
  final VoidCallback onUp;
  final VoidCallback onEnter;
  final VoidCallback onDown;

  /// Forward / back are optional: the first screen has only right, the second
  /// only left.
  final VoidCallback? onLeft;
  final VoidCallback? onRight;

  final double keyWidth;
  final double keyHeight;
  final double iconSize;
  final double gap;
  final double pageGap;
  final bool boxPageKey;
  final double bottomPad;
  final bool emphasizeEnter;

  @override
  Widget build(BuildContext context) {
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        _PadButton(
          palette: palette,
          arrow: 1,
          onTap: onUp,
          repeat: true,
          width: keyWidth,
          height: keyHeight,
          iconSize: iconSize,
        ),
        SizedBox(height: gap),
        _PadButton(
          palette: palette,
          arrow: 5,
          onTap: onEnter,
          actOnRelease: true,
          width: keyWidth,
          height: keyHeight,
          iconSize: iconSize,
          emphasized: emphasizeEnter,
        ),
        SizedBox(height: gap),
        _PadButton(
          palette: palette,
          arrow: 3,
          onTap: onDown,
          repeat: true,
          width: keyWidth,
          height: keyHeight,
          iconSize: iconSize,
        ),
        if (onLeft != null || onRight != null) ...[
          SizedBox(height: pageGap),
          if (onLeft != null)
            _PadButton(
              palette: palette,
              arrow: 4,
              onTap: onLeft!,
              actOnRelease: true,
              boxed: boxPageKey,
              width: keyWidth,
              height: keyHeight,
              iconSize: iconSize,
            ),
          if (onLeft != null && onRight != null) SizedBox(height: gap),
          if (onRight != null)
            _PadButton(
              palette: palette,
              arrow: 2,
              onTap: onRight!,
              actOnRelease: true,
              boxed: boxPageKey,
              width: keyWidth,
              height: keyHeight,
              iconSize: iconSize,
            ),
        ],
        if (bottomPad > 0) SizedBox(height: bottomPad),
      ],
    );
  }
}

class _PadButton extends StatefulWidget {
  const _PadButton({
    required this.palette,
    required this.onTap,
    this.arrow = 0,
    this.repeat = false,
    this.actOnRelease = false,
    this.boxed = true,
    this.width = 74,
    this.height = 56,
    this.iconSize = 24,
    this.emphasized = false,
  });

  final Palette palette;

  /// 1 up, 2 right, 3 down, 4 left, 5 enter.
  final int arrow;

  /// Hold to keep firing [onTap] (after a short delay, then steadily).
  final bool repeat;

  /// Fire [onTap] on release instead of press (safer for enter/back/forward).
  final bool actOnRelease;

  /// Draw the keycap frame. Page arrows are deliberately unboxed and muted.
  final bool boxed;
  final double width;
  final double height;
  final double iconSize;
  final bool emphasized;
  final VoidCallback onTap;

  @override
  State<_PadButton> createState() => _PadButtonState();
}

class _PadButtonState extends State<_PadButton> {
  bool _pressed = false;
  Timer? _hold;

  void _set(bool value) {
    if (_pressed == value) return;
    setState(() => _pressed = value);
  }

  void _begin() {
    _set(true);
    if (!widget.actOnRelease) {
      if (widget.repeat) HapticFeedback.selectionClick();
      widget.onTap();
    }
    if (!widget.repeat) return;
    _hold?.cancel();
    // First repeat after a deliberate hold, then a steady cadence.
    _hold = Timer(const Duration(milliseconds: 350), () {
      _hold = Timer.periodic(
        const Duration(milliseconds: 110),
        (_) => widget.onTap(),
      );
    });
  }

  void _end({bool cancelled = false}) {
    _set(false);
    _hold?.cancel();
    _hold = null;
    if (!cancelled && widget.actOnRelease) {
      HapticFeedback.lightImpact();
      widget.onTap();
    }
  }

  @override
  void dispose() {
    _hold?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final p = widget.palette;
    // Raw pointer events for press/release, because a long hold makes the tap
    // recogniser lose the arena (onTapCancel) and that used to kill the repeat.
    // The outer GestureDetector claims the long press so the page's
    // long-press-to-settings cannot steal it.
    final icon = Image(
      image: _padAssets[widget.arrow]!,
      width: widget.iconSize,
      height: widget.iconSize,
      color: widget.boxed ? p.accent : (_pressed ? p.fg : p.muted),
      colorBlendMode: BlendMode.srcIn,
      filterQuality: FilterQuality.low,
      excludeFromSemantics: true,
    );
    final semanticsLabel = switch (widget.arrow) {
      1 => 'up',
      2 => 'right',
      3 => 'down',
      4 => 'left',
      5 => 'enter',
      _ => null,
    };
    return Semantics(
      button: true,
      label: semanticsLabel,
      child: GestureDetector(
        onLongPress: () {},
        child: Listener(
          behavior: HitTestBehavior.opaque,
          onPointerDown: (_) => _begin(),
          onPointerUp: (_) => _end(),
          onPointerCancel: (_) => _end(cancelled: true),
          child: widget.boxed
              ? _KeySurface(
                  palette: p,
                  pressed: _pressed,
                  width: widget.width,
                  height: widget.height,
                  emphasized: widget.emphasized,
                  child: icon,
                )
              : Container(
                  width: widget.width,
                  height: widget.height,
                  alignment: Alignment.center,
                  decoration: BoxDecoration(
                    color: _pressed
                        ? p.fg.withValues(alpha: 0.10)
                        : Colors.transparent,
                    borderRadius: BorderRadius.circular(8),
                  ),
                  child: icon,
                ),
        ),
      ),
    );
  }
}

class _QuietTap extends StatefulWidget {
  const _QuietTap({required this.onTap, required this.child});

  final VoidCallback onTap;
  final Widget child;

  @override
  State<_QuietTap> createState() => _QuietTapState();
}

class _QuietTapState extends State<_QuietTap> {
  bool _pressed = false;

  void _set(bool value) {
    if (_pressed == value) return;
    setState(() => _pressed = value);
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      behavior: HitTestBehavior.opaque,
      onTapDown: (_) => _set(true),
      onTapCancel: () => _set(false),
      onTapUp: (_) => _set(false),
      onTap: widget.onTap,
      child: Opacity(opacity: _pressed ? 0.4 : 1, child: widget.child),
    );
  }
}

class _AppsPage extends StatefulWidget {
  const _AppsPage({
    super.key,
    required this.palette,
    required this.apps,
    required this.loaded,
    required this.active,
    required this.onLaunch,
    required this.onSettings,
    required this.onLeft,
  });

  final Palette palette;
  final List<AppEntry> apps;
  final bool loaded;

  /// Whether this screen is the current page. Keeps the block cursor timer off
  /// while the apps page is kept alive behind the home screen.
  final bool active;
  final ValueChanged<String> onLaunch;
  final VoidCallback onSettings;
  final VoidCallback onLeft;

  @override
  State<_AppsPage> createState() => _AppsPageState();
}

class _AppsPageState extends State<_AppsPage>
    with AutomaticKeepAliveClientMixin {
  /// With the IME up, the apps pad's down key bottom sits ~132 dp above the
  /// bottom of the 780 dp canvas (56 dp key + 12 + 56 + 12 + 56 from the pad
  /// top, with an 8 dp page inset below). Lift by whatever the keyboard covers
  /// beyond that, plus a 14 dp gap, so up / enter / down stay above the
  /// keyboard. 132 - 14 = 118.
  static const double _keyboardClearance = 118;
  static const double _maxKeyboardLift = 220;

  final TextEditingController _controller = TextEditingController();
  final FocusNode _searchFocus = FocusNode(debugLabel: 'app search');
  final ScrollController _scroll = ScrollController();
  final ValueNotifier<int> _selected = ValueNotifier<int>(0);
  final Map<String, GlobalKey> _rowKeys = {};
  final GlobalKey _listKey = GlobalKey();
  int _lastSyncMs = 0;
  int _suppressSyncUntilMs = 0;
  bool _focused = false;
  bool _suspendSync = false;
  String _query = '';
  List<AppEntry> _filteredApps = const [];

  @override
  bool get wantKeepAlive => true;

  @override
  void initState() {
    super.initState();
    _filteredApps = widget.apps;
  }

  @override
  void didUpdateWidget(covariant _AppsPage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (identical(oldWidget.apps, widget.apps)) return;
    final packages = widget.apps.map((app) => app.package).toSet();
    _rowKeys.removeWhere((package, _) => !packages.contains(package));
    _filteredApps = _filter(widget.apps, _query);
  }

  @override
  void dispose() {
    _selected.dispose();
    _controller.dispose();
    _searchFocus.dispose();
    _scroll.dispose();
    super.dispose();
  }

  /// Clear an active search and drop the keyboard. Called by the launcher when
  /// this page is left, so a stale filter is not waiting on return.
  void resetSearch() {
    _searchFocus.unfocus();
    if (_query.isEmpty) return;
    _controller.clear();
    _applyQuery('');
  }

  /// Filtered app list, cached until the query or the installed apps change.
  /// The old getter rebuilt a 170-entry list on every scroll-driven frame.
  List<AppEntry> _filter(List<AppEntry> apps, String rawQuery) {
    final query = rawQuery.trim().toLowerCase();
    if (query.isEmpty) return apps;
    return apps
        .where((app) => app.search.contains(query))
        .toList(growable: false);
  }

  GlobalKey _rowKey(String package) =>
      _rowKeys.putIfAbsent(package, () => GlobalKey());

  void _move(int delta, List<AppEntry> items) {
    if (items.isEmpty) return;
    final current = _selected.value.clamp(0, items.length - 1);
    final next = (current + delta) % items.length;
    _selected.value = next < 0 ? next + items.length : next;
    final key = _rowKey(items[_selected.value].package);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final context = key.currentContext;
      if (context == null) return;
      final renderObject = context.findRenderObject();
      // Only scroll the vertical list. `Scrollable.ensureVisible` would also
      // drag the horizontal PageView toward the 0.4 alignment, which made the
      // whole screen twitch sideways and snap back.
      final scrollable = Scrollable.maybeOf(context);
      if (renderObject == null || scrollable == null) return;
      _suspendSync = true;
      _suppressSyncUntilMs = DateTime.now().millisecondsSinceEpoch + 400;
      scrollable.position
          .ensureVisible(
            renderObject,
            alignment: 0.4,
            duration: const Duration(milliseconds: 160),
            curve: Curves.easeOut,
          )
          .whenComplete(() => _suspendSync = false);
    });
  }

  /// When the user scrolls with touch, move the cursor to the row nearest the
  /// middle of the viewport, so it is always visible.
  void _syncSelectionToViewport(List<AppEntry> items) {
    if (items.isEmpty) return;
    final listBox = _listKey.currentContext?.findRenderObject() as RenderBox?;
    if (listBox == null || !listBox.hasSize) return;
    final listTop = listBox.localToGlobal(Offset.zero).dy;
    final target = listTop + listBox.size.height * 0.5;
    var bestIndex = -1;
    var bestDistance = double.infinity;
    for (var i = 0; i < items.length; i++) {
      final context = _rowKeys[items[i].package]?.currentContext;
      final box = context?.findRenderObject();
      if (box is! RenderBox || !box.hasSize) continue;
      final center = box.localToGlobal(Offset(0, box.size.height / 2)).dy;
      final distance = (center - target).abs();
      if (distance < bestDistance) {
        bestDistance = distance;
        bestIndex = i;
      }
    }
    final current = _selected.value.clamp(0, items.length - 1);
    if (bestIndex >= 0 && bestIndex != current) {
      _selected.value = bestIndex;
    }
  }

  bool _onScroll(ScrollNotification notification, List<AppEntry> items) {
    if (_suspendSync) return false;
    final nowMs = DateTime.now().millisecondsSinceEpoch;
    if (nowMs < _suppressSyncUntilMs) return false;
    if (notification is ScrollUpdateNotification &&
        notification.dragDetails != null) {
      // ~16 Hz is plenty for a cursor following a drag.
      if (nowMs - _lastSyncMs < 60) return false;
      _lastSyncMs = nowMs;
      _syncSelectionToViewport(items);
    } else if (notification is ScrollEndNotification) {
      _syncSelectionToViewport(items);
    }
    return false;
  }

  /// Filtering resets the list to the top and suppresses the scroll-sync for a
  /// beat, otherwise the jump would immediately re-select the middle row.
  void _applyQuery(String value) {
    setState(() {
      _query = value;
      _filteredApps = _filter(widget.apps, value);
    });
    _selected.value = 0;
    _suppressSyncUntilMs = DateTime.now().millisecondsSinceEpoch + 300;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (_scroll.hasClients) _scroll.jumpTo(0);
    });
  }

  void _enter(List<AppEntry> items) {
    if (items.isEmpty) return;
    final index = _selected.value.clamp(0, items.length - 1);
    widget.onLaunch(items[index].package);
  }

  @override
  Widget build(BuildContext context) {
    super.build(context);
    final p = widget.palette;
    final apps = _filteredApps;
    final keyboardInset = MediaQuery.viewInsetsOf(context).bottom;
    final padLift = keyboardInset == 0
        ? 0.0
        : (keyboardInset - _keyboardClearance).clamp(0.0, _maxKeyboardLift);
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 16),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const SizedBox(height: 20),
            TextFieldTapRegion(
              child: Focus(
                onFocusChange: (value) => setState(() => _focused = value),
                child: GestureDetector(
                  behavior: HitTestBehavior.opaque,
                  // The whole box is a target, including the prompt and the
                  // padding around the narrow editable area.
                  onTap: _searchFocus.requestFocus,
                  child: Container(
                    height: 52,
                    padding: const EdgeInsets.symmetric(horizontal: 14),
                    decoration: BoxDecoration(
                      border: Border.all(
                        color: _focused ? p.fg : p.line,
                        width: 1,
                      ),
                      borderRadius: BorderRadius.circular(2),
                    ),
                    child: Row(
                      children: [
                        Text(
                          '${p.style.prompt} ',
                          style: TextStyle(
                            color: p.accent,
                            fontSize: p.scaled(15),
                            height: 1.2,
                          ),
                        ),
                        Expanded(
                          child: TextField(
                            controller: _controller,
                            focusNode: _searchFocus,
                            cursorWidth: 1.2,
                            cursorColor: p.fg,
                            style: TextStyle(
                              color: p.fg,
                              fontSize: p.scaled(15),
                              height: 1.2,
                            ),
                            decoration: InputDecoration(
                              border: InputBorder.none,
                              isDense: true,
                              hintText: 'search apps',
                              hintStyle: TextStyle(
                                color: p.muted,
                                fontSize: p.scaled(15),
                                height: 1.2,
                              ),
                            ),
                            onChanged: _applyQuery,
                            // A tap on the list or pad should get the keyboard
                            // out of the way without needing system back.
                            onTapOutside: (_) => _searchFocus.unfocus(),
                          ),
                        ),
                        if (_query.isNotEmpty)
                          Semantics(
                            button: true,
                            label: 'clear search',
                            child: _QuietTap(
                              onTap: () {
                                _controller.clear();
                                _applyQuery('');
                              },
                              child: SizedBox(
                                width: 44,
                                height: 44,
                                child: Align(
                                  alignment: Alignment.centerRight,
                                  child: Text(
                                    'x',
                                    style: TextStyle(
                                      color: p.muted,
                                      fontSize: p.scaled(20),
                                      height: 1.2,
                                    ),
                                  ),
                                ),
                              ),
                            ),
                          ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
            const SizedBox(height: 14),
            Expanded(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.center,
                children: [
                  Expanded(
                    // The pad and search field do not depend on the cursor;
                    // only this list has to rebuild when the selection moves.
                    child: ValueListenableBuilder<int>(
                      valueListenable: _selected,
                      builder: (context, rawSelected, _) {
                        final selected = apps.isEmpty
                            ? 0
                            : rawSelected.clamp(0, apps.length - 1);
                        if (!widget.loaded) {
                          return const SizedBox.shrink();
                        }
                        return Container(
                          decoration: BoxDecoration(
                            color: p.surface,
                            border: Border.all(color: p.line, width: 1),
                            borderRadius: BorderRadius.circular(10),
                          ),
                          clipBehavior: Clip.antiAlias,
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Expanded(
                                child: apps.isEmpty
                                    ? Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          18,
                                          14,
                                          18,
                                          8,
                                        ),
                                        child: Align(
                                          alignment: Alignment.topLeft,
                                          child: Text(
                                            'no matches',
                                            style: _cardStyle(p, p.muted),
                                          ),
                                        ),
                                      )
                                    : NotificationListener<ScrollNotification>(
                                        onNotification: (n) =>
                                            _onScroll(n, apps),
                                        child: ListView.builder(
                                          key: _listKey,
                                          controller: _scroll,
                                          padding: const EdgeInsets.fromLTRB(
                                            18,
                                            14,
                                            18,
                                            8,
                                          ),
                                          addAutomaticKeepAlives: false,
                                          addRepaintBoundaries: false,
                                          itemCount: apps.length,
                                          itemBuilder: (context, index) {
                                            final app = apps[index];
                                            final isSelected =
                                                index == selected;
                                            final showHeader =
                                                index == 0 ||
                                                app.label[0].toUpperCase() !=
                                                    apps[index - 1].label[0]
                                                        .toUpperCase();
                                            final style = _cardStyle(
                                              p,
                                              isSelected ? p.accent : p.fg,
                                              bold: isSelected,
                                            );
                                            return Column(
                                              crossAxisAlignment:
                                                  CrossAxisAlignment.start,
                                              children: [
                                                if (showHeader)
                                                  Padding(
                                                    padding: EdgeInsets.only(
                                                      top: index == 0 ? 0 : 16,
                                                      bottom: 4,
                                                    ),
                                                    child: Text(
                                                      '[${app.label[0].toUpperCase()}]',
                                                      style: TextStyle(
                                                        color: p.muted,
                                                        fontSize: p.scaled(11),
                                                        letterSpacing: 1,
                                                        height: 1.2,
                                                      ),
                                                    ),
                                                  ),
                                                Container(
                                                  key: _rowKey(app.package),
                                                  child: Row(
                                                    crossAxisAlignment:
                                                        CrossAxisAlignment
                                                            .center,
                                                    children: [
                                                      Text(
                                                        isSelected
                                                            ? '> '
                                                            : '  ',
                                                        style: style,
                                                      ),
                                                      Flexible(
                                                        child: Text(
                                                          p.label(app.label),
                                                          maxLines: 1,
                                                          overflow: TextOverflow
                                                              .ellipsis,
                                                          style: style,
                                                        ),
                                                      ),
                                                      if (isSelected)
                                                        _BlinkingCursor(
                                                          color: p.accent,
                                                          active: widget.active,
                                                        ),
                                                    ],
                                                  ),
                                                ),
                                              ],
                                            );
                                          },
                                        ),
                                      ),
                              ),
                              Padding(
                                padding: const EdgeInsets.only(
                                  top: 8,
                                  bottom: 12,
                                ),
                                child: Center(
                                  child: _TerminalAction(
                                    palette: p,
                                    label: 'settings',
                                    glyph: _ActionGlyph.settings,
                                    width: 88,
                                    onTap: widget.onSettings,
                                  ),
                                ),
                              ),
                            ],
                          ),
                        );
                      },
                    ),
                  ),
                  const SizedBox(width: 12),
                  Align(
                    alignment: Alignment.bottomRight,
                    child: Padding(
                      padding: EdgeInsets.only(bottom: padLift),
                      child: _NavPad(
                        palette: p,
                        onUp: () => _move(-1, apps),
                        onEnter: () => _enter(apps),
                        onDown: () => _move(1, apps),
                        onLeft: widget.onLeft,
                        gap: _homeKeyGap,
                        pageGap: _homePageGap,
                        boxPageKey: true,
                        emphasizeEnter: true,
                      ),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 8),
          ],
        ),
      ),
    );
  }
}

class SettingsSheet extends StatefulWidget {
  const SettingsSheet({
    super.key,
    required this.palette,
    required this.styleId,
    required this.favorites,
    required this.onEditFavorites,
    required this.onStyleSelected,
    required this.onSetWallpaper,
    required this.onOpenHomeSettings,
  });

  final Palette palette;
  final String styleId;
  final List<String> favorites;
  final Future<void> Function() onEditFavorites;
  final ValueChanged<String> onStyleSelected;
  final Future<void> Function() onSetWallpaper;
  final Future<Object?> Function() onOpenHomeSettings;

  @override
  State<SettingsSheet> createState() => _SettingsSheetState();
}

class _SettingsSheetState extends State<SettingsSheet> {
  @override
  Widget build(BuildContext context) {
    final p = widget.palette;
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(28, 16, 28, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Center(
              child: Container(
                width: 36,
                height: 3,
                decoration: BoxDecoration(
                  color: p.line,
                  borderRadius: BorderRadius.circular(2),
                ),
              ),
            ),
            const SizedBox(height: 26),
            Text(
              'style',
              style: TextStyle(
                color: p.muted,
                fontSize: 11,
                letterSpacing: 2,
                fontWeight: FontWeight.w500,
              ),
            ),
            const SizedBox(height: 12),
            Column(
              children: [
                Row(
                  children: [
                    Expanded(
                      child: _Choice(
                        label: 'green',
                        selected: widget.styleId == 'green',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('green');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _Choice(
                        label: 'amber',
                        selected: widget.styleId == 'amber',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('amber');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _Choice(
                        label: 'dos',
                        selected: widget.styleId == 'dos',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('dos');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    Expanded(
                      child: _Choice(
                        label: 'solarized',
                        selected: widget.styleId == 'solarized',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('solarized');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _Choice(
                        label: 'ubuntu',
                        selected: widget.styleId == 'ubuntu',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('ubuntu');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: _Choice(
                        label: 'paper',
                        selected: widget.styleId == 'paper',
                        palette: p,
                        onTap: () {
                          widget.onStyleSelected('paper');
                          Navigator.of(context).pop();
                        },
                      ),
                    ),
                  ],
                ),
              ],
            ),
            const SizedBox(height: 28),
            _SheetRow(
              palette: p,
              label: 'lock screen wallpaper',
              trailing: 'set ›',
              onTap: () {
                widget.onSetWallpaper();
                Navigator.of(context).pop();
              },
            ),
            _SheetRow(
              palette: p,
              label: 'edit favourites',
              trailing: '${widget.favorites.length} ›',
              onTap: () async {
                Navigator.of(context).pop();
                await widget.onEditFavorites();
              },
            ),
            _SheetRow(
              palette: p,
              label: 'set as home app',
              trailing: '›',
              onTap: () {
                widget.onOpenHomeSettings();
                Navigator.of(context).pop();
              },
            ),
            const SizedBox(height: 18),
            Text(
              'srj terminal phone',
              style: TextStyle(
                color: p.muted,
                fontSize: 11,
                letterSpacing: 0.6,
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _Choice extends StatelessWidget {
  const _Choice({
    required this.label,
    required this.selected,
    required this.palette,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final Palette palette;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final p = palette;
    return GestureDetector(
      onTap: onTap,
      child: Container(
        alignment: Alignment.center,
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 9),
        decoration: BoxDecoration(
          border: Border.all(color: selected ? p.fg : p.line, width: 1),
          borderRadius: BorderRadius.circular(2),
        ),
        child: Text(
          label,
          style: TextStyle(
            color: selected ? p.fg : p.muted,
            fontSize: p.scaled(13),
            letterSpacing: 0.4,
          ),
        ),
      ),
    );
  }
}

class _SheetRow extends StatelessWidget {
  const _SheetRow({
    required this.palette,
    required this.label,
    required this.trailing,
    required this.onTap,
  });

  final Palette palette;
  final String label;
  final String trailing;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 13),
        child: Row(
          children: [
            Expanded(
              child: Text(
                label,
                style: TextStyle(
                  color: palette.fg,
                  fontSize: 17,
                  fontWeight: FontWeight.w300,
                ),
              ),
            ),
            Text(
              trailing,
              style: TextStyle(color: palette.muted, fontSize: 15),
            ),
          ],
        ),
      ),
    );
  }
}

class FavoritesEditor extends StatefulWidget {
  const FavoritesEditor({
    super.key,
    required this.palette,
    required this.apps,
    required this.selected,
  });

  final Palette palette;
  final List<AppEntry> apps;
  final List<String> selected;

  @override
  State<FavoritesEditor> createState() => _FavoritesEditorState();
}

class _FavoritesEditorState extends State<FavoritesEditor> {
  // A set literal is a LinkedHashSet, so contains() is O(1) and the insertion
  // order (the favourites order) is preserved when it is returned.
  late final Set<String> _selected = {...widget.selected};

  void _toggle(String package) {
    setState(() {
      if (!_selected.remove(package)) _selected.add(package);
    });
  }

  void _done() => Navigator.of(context).pop(_selected.toList());

  @override
  Widget build(BuildContext context) {
    final p = widget.palette;
    return Scaffold(
      backgroundColor: p.bg,
      appBar: AppBar(
        backgroundColor: p.bg,
        elevation: 0,
        scrolledUnderElevation: 0,
        titleSpacing: 0,
        leadingWidth: 64,
        leading: GestureDetector(
          onTap: _done,
          child: Padding(
            padding: const EdgeInsets.only(left: 20),
            child: Align(
              alignment: Alignment.centerLeft,
              child: Text(
                '[<]',
                style: TextStyle(color: p.fg, fontSize: p.scaled(15)),
              ),
            ),
          ),
        ),
        title: Text(
          'favourites',
          style: TextStyle(
            color: p.muted,
            fontSize: 13,
            letterSpacing: 0.8,
            fontWeight: FontWeight.w400,
          ),
        ),
        actions: [
          TextButton(
            onPressed: _done,
            child: Text('done', style: TextStyle(color: p.fg, fontSize: 14)),
          ),
        ],
      ),
      body: ListView.builder(
        padding: const EdgeInsets.symmetric(horizontal: 30, vertical: 8),
        addAutomaticKeepAlives: false,
        addRepaintBoundaries: false,
        itemCount: widget.apps.length,
        itemBuilder: (context, index) {
          final app = widget.apps[index];
          final selected = _selected.contains(app.package);
          return _QuietTap(
            onTap: () => _toggle(app.package),
            child: Padding(
              padding: const EdgeInsets.symmetric(vertical: 11),
              child: Row(
                children: [
                  Expanded(
                    child: Text(
                      app.label,
                      style: TextStyle(
                        color: selected ? p.fg : p.muted,
                        fontSize: p.scaled(18),
                        fontWeight: FontWeight.w300,
                      ),
                    ),
                  ),
                  if (selected)
                    Container(
                      width: 5,
                      height: 5,
                      decoration: BoxDecoration(
                        color: p.fg,
                        shape: BoxShape.circle,
                      ),
                    ),
                ],
              ),
            ),
          );
        },
      ),
    );
  }
}
