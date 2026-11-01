import 'package:flutter/material.dart';
import '../services/channel_service.dart';
import 'hls_player_widget.dart';

class SeriesScreen extends StatefulWidget {
  const SeriesScreen({super.key});

  @override
  State<SeriesScreen> createState() => _SeriesScreenState();
}

class _SeriesScreenState extends State<SeriesScreen> {
  final _service = ChannelService();

  List<Series>   _all        = [];
  List<Series>   _filtered   = [];
  List<Category> _categories = [];
  String?        _selectedCategoryId;
  String         _search     = '';
  bool           _loading    = true;
  String?        _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() { _loading = true; _error = null; });
    final result = await _service.fetchSeries();
    if (!mounted) return;
    setState(() {
      _loading    = false;
      _error      = result.error;
      _all        = result.series;
      _categories = result.categories;
      _filtered   = result.series;
    });
  }

  void _applyFilter() {
    setState(() {
      _filtered = _all.where((s) {
        final matchCat    = _selectedCategoryId == null || s.categoryId == _selectedCategoryId;
        final matchSearch = _search.isEmpty || s.name.toLowerCase().contains(_search.toLowerCase());
        return matchCat && matchSearch;
      }).toList();
    });
  }

  @override
  Widget build(BuildContext context) {
    final isWide = MediaQuery.of(context).size.width > 700;

    return Scaffold(
      backgroundColor: const Color(0xFF0f0f13),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1a1a22),
        elevation: 0,
        title: const Text('Series',
            style: TextStyle(color: Color(0xFFE8E8E8), fontWeight: FontWeight.w700)),
        actions: [
          if (!_loading && _error == null)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 8),
              child: SizedBox(
                width: isWide ? 260 : 140,
                child: TextField(
                  onChanged: (v) { _search = v; _applyFilter(); },
                  style: const TextStyle(color: Color(0xFFE8E8E8), fontSize: 14),
                  decoration: InputDecoration(
                    hintText: 'Search series…',
                    hintStyle: const TextStyle(color: Color(0xFF555566), fontSize: 13),
                    prefixIcon: const Icon(Icons.search, color: Color(0xFF5A8AEF), size: 18),
                    contentPadding: const EdgeInsets.symmetric(vertical: 0),
                    filled: true,
                    fillColor: const Color(0xFF12121a),
                    border: OutlineInputBorder(borderRadius: BorderRadius.circular(8),
                        borderSide: const BorderSide(color: Color(0xFF2a2a35))),
                    enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(8),
                        borderSide: const BorderSide(color: Color(0xFF2a2a35))),
                    focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.circular(8),
                        borderSide: const BorderSide(color: Color(0xFF5A8AEF))),
                  ),
                ),
              ),
            ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator(color: Color(0xFF5A8AEF)))
          : _error != null
              ? _ErrView(message: _error!, onRetry: _load)
              : _filtered.isEmpty
                  ? const Center(child: Text('No series found', style: TextStyle(color: Color(0xFF555566))))
                  : isWide
                      ? Row(children: [
                          _Sidebar(
                            categories: _categories,
                            selected: _selectedCategoryId,
                            onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                          ),
                          Expanded(child: _SeriesGrid(series: _filtered)),
                        ])
                      : Column(children: [
                          _Chips(
                            categories: _categories,
                            selected: _selectedCategoryId,
                            onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                          ),
                          Expanded(child: _SeriesGrid(series: _filtered)),
                        ]),
    );
  }
}

// ── Sidebar ───────────────────────────────────────────────────────────────────

class _Sidebar extends StatelessWidget {
  final List<Category> categories;
  final String? selected;
  final ValueChanged<String?> onSelect;
  const _Sidebar({required this.categories, required this.selected, required this.onSelect});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 200,
      child: Container(
        color: const Color(0xFF12121a),
        child: ListView(children: [
          _SideItem(label: 'All Series', id: null, selected: selected == null, onTap: onSelect),
          ...categories.map((c) => _SideItem(label: c.name, id: c.id, selected: selected == c.id, onTap: onSelect)),
        ]),
      ),
    );
  }
}

class _SideItem extends StatelessWidget {
  final String label;
  final String? id;
  final bool selected;
  final ValueChanged<String?> onTap;
  const _SideItem({required this.label, required this.id, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: () => onTap(id),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 11),
        decoration: BoxDecoration(
          color: selected ? const Color(0xFF5A8AEF).withOpacity(0.15) : Colors.transparent,
          border: Border(left: BorderSide(
              color: selected ? const Color(0xFF5A8AEF) : Colors.transparent, width: 3)),
        ),
        child: Text(label, maxLines: 1, overflow: TextOverflow.ellipsis,
            style: TextStyle(
              color: selected ? const Color(0xFF5A8AEF) : const Color(0xFFB0B0C0),
              fontSize: 13,
              fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
            )),
      ),
    );
  }
}

class _Chips extends StatelessWidget {
  final List<Category> categories;
  final String? selected;
  final ValueChanged<String?> onSelect;
  const _Chips({required this.categories, required this.selected, required this.onSelect});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      height: 44,
      child: ListView(
        scrollDirection: Axis.horizontal,
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 6),
        children: [
          _Chip(label: 'All', id: null, selected: selected == null, onTap: onSelect),
          ...categories.map((c) => _Chip(label: c.name, id: c.id, selected: selected == c.id, onTap: onSelect)),
        ],
      ),
    );
  }
}

class _Chip extends StatelessWidget {
  final String label;
  final String? id;
  final bool selected;
  final ValueChanged<String?> onTap;
  const _Chip({required this.label, required this.id, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: () => onTap(id),
      child: Container(
        margin: const EdgeInsets.only(right: 8),
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
        decoration: BoxDecoration(
          color: selected ? const Color(0xFF5A8AEF) : const Color(0xFF1a1a22),
          borderRadius: BorderRadius.circular(20),
          border: Border.all(color: selected ? const Color(0xFF5A8AEF) : const Color(0xFF2a2a35)),
        ),
        child: Text(label, style: TextStyle(
          color: selected ? Colors.white : const Color(0xFFB0B0C0),
          fontSize: 12,
          fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
        )),
      ),
    );
  }
}

// ── Grid ──────────────────────────────────────────────────────────────────────

class _SeriesGrid extends StatelessWidget {
  final List<Series> series;
  const _SeriesGrid({required this.series});

  @override
  Widget build(BuildContext context) {
    final width      = MediaQuery.of(context).size.width;
    final crossCount = (width / 140).floor().clamp(2, 8);

    return GridView.builder(
      padding: const EdgeInsets.all(12),
      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: crossCount,
        crossAxisSpacing: 10,
        mainAxisSpacing: 10,
        childAspectRatio: 0.6,
      ),
      itemCount: series.length,
      itemBuilder: (context, i) => _SeriesTile(series: series[i]),
    );
  }
}

class _SeriesTile extends StatelessWidget {
  final Series series;
  const _SeriesTile({required this.series});

  @override
  Widget build(BuildContext context) {
    return Material(
      color: const Color(0xFF1a1a22),
      borderRadius: BorderRadius.circular(8),
      child: InkWell(
        borderRadius: BorderRadius.circular(8),
        onTap: () => _showDetail(context),
        child: ClipRRect(
          borderRadius: BorderRadius.circular(8),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Expanded(
                child: series.cover.isNotEmpty
                    ? Image.network(series.cover, fit: BoxFit.cover,
                        errorBuilder: (_, __, ___) => _PosterPlaceholder(name: series.name))
                    : _PosterPlaceholder(name: series.name),
              ),
              Padding(
                padding: const EdgeInsets.all(6),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(series.name, maxLines: 2, overflow: TextOverflow.ellipsis,
                      style: const TextStyle(color: Color(0xFFE8E8E8), fontSize: 11, height: 1.3)),
                  if (series.year.isNotEmpty)
                    Text(series.year,
                        style: const TextStyle(color: Color(0xFF666677), fontSize: 10)),
                ]),
              ),
            ],
          ),
        ),
      ),
    );
  }

  void _showDetail(BuildContext context) {
    showDialog(
      context: context,
      builder: (_) => _SeriesDetail(series: series),
    );
  }
}

class _PosterPlaceholder extends StatelessWidget {
  final String name;
  const _PosterPlaceholder({required this.name});

  @override
  Widget build(BuildContext context) {
    return Container(
      color: const Color(0xFF12121a),
      child: Column(mainAxisAlignment: MainAxisAlignment.center, children: [
        const Icon(Icons.tv, color: Color(0xFF333344), size: 40),
        const SizedBox(height: 8),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8),
          child: Text(name, maxLines: 3, overflow: TextOverflow.ellipsis,
              textAlign: TextAlign.center,
              style: const TextStyle(color: Color(0xFF555566), fontSize: 11)),
        ),
      ]),
    );
  }
}

// ── Series detail dialog ──────────────────────────────────────────────────────

class _SeriesDetail extends StatefulWidget {
  final Series series;
  const _SeriesDetail({required this.series});

  @override
  State<_SeriesDetail> createState() => _SeriesDetailState();
}

class _SeriesDetailState extends State<_SeriesDetail> {
  final _service = ChannelService();

  bool   _loading = true;
  String? _error;
  Map<String, List<Episode>> _episodesBySeason = {};
  String? _selectedSeason;

  @override
  void initState() {
    super.initState();
    _loadInfo();
  }

  Future<void> _loadInfo() async {
    setState(() { _loading = true; _error = null; });
    final result = await _service.fetchSeriesInfo(widget.series.id);
    if (!mounted) return;
    final seasons = result.episodesByseason;
    final firstSeason = seasons.keys.isNotEmpty
        ? (seasons.keys.toList()..sort()).first
        : null;
    setState(() {
      _loading          = false;
      _error            = result.error;
      _episodesBySeason = seasons;
      _selectedSeason   = firstSeason;
    });
  }

  List<String> get _sortedSeasons {
    final keys = _episodesBySeason.keys.toList();
    keys.sort((a, b) {
      final ia = int.tryParse(a) ?? 0;
      final ib = int.tryParse(b) ?? 0;
      return ia.compareTo(ib);
    });
    return keys;
  }

  @override
  Widget build(BuildContext context) {
    final series = widget.series;

    final screenH  = MediaQuery.of(context).size.height;
    final maxHeight = (screenH * 0.9).clamp(400.0, 720.0);

    return Dialog(
      backgroundColor: const Color(0xFF1a1a22),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      child: ConstrainedBox(
        constraints: BoxConstraints(maxWidth: 560, maxHeight: maxHeight),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          // Header with poster
          if (series.cover.isNotEmpty)
            ClipRRect(
              borderRadius: const BorderRadius.vertical(top: Radius.circular(12)),
              child: AspectRatio(
                aspectRatio: 16 / 9,
                child: Image.network(series.cover, fit: BoxFit.cover,
                    errorBuilder: (_, __, ___) => Container(
                      color: const Color(0xFF12121a),
                      child: const Icon(Icons.tv, color: Color(0xFF333344), size: 48),
                    )),
              ),
            ),

          // Title row
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 12, 8, 0),
            child: Row(children: [
              Expanded(child: Text(series.name,
                  style: const TextStyle(color: Color(0xFFE8E8E8),
                      fontSize: 16, fontWeight: FontWeight.w700))),
              IconButton(icon: const Icon(Icons.close, color: Color(0xFF888888)),
                  onPressed: () => Navigator.of(context).pop()),
            ]),
          ),

          // Meta row
          Padding(
            padding: const EdgeInsets.fromLTRB(16, 2, 16, 0),
            child: Row(children: [
              if (series.year.isNotEmpty)
                Text(series.year,
                    style: const TextStyle(color: Color(0xFF666677), fontSize: 12)),
              if (series.year.isNotEmpty && series.rating.isNotEmpty)
                const Text('  ·  ', style: TextStyle(color: Color(0xFF444455), fontSize: 12)),
              if (series.rating.isNotEmpty)
                Row(mainAxisSize: MainAxisSize.min, children: [
                  const Icon(Icons.star, color: Color(0xFFFFBB33), size: 14),
                  const SizedBox(width: 3),
                  Text(series.rating,
                      style: const TextStyle(color: Color(0xFFB0B0C0), fontSize: 12)),
                ]),
            ]),
          ),

          if (series.plot.isNotEmpty)
            Padding(
              padding: const EdgeInsets.fromLTRB(16, 8, 16, 0),
              child: Text(series.plot, maxLines: 3, overflow: TextOverflow.ellipsis,
                  style: const TextStyle(color: Color(0xFFB0B0C0), fontSize: 13, height: 1.5)),
            ),

          const SizedBox(height: 12),

          // Season / episode body
          Expanded(
            child: _loading
                ? const Center(child: CircularProgressIndicator(color: Color(0xFF5A8AEF)))
                : _error != null
                    ? Center(child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Text(_error!, style: const TextStyle(color: Color(0xFFEF5A5A))),
                      ))
                    : _episodesBySeason.isEmpty
                        ? const Center(child: Text('No episodes found',
                            style: TextStyle(color: Color(0xFF555566))))
                        : Column(children: [
                            // Season picker
                            if (_sortedSeasons.length > 1)
                              SizedBox(
                                height: 38,
                                child: ListView(
                                  scrollDirection: Axis.horizontal,
                                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
                                  children: _sortedSeasons.map((s) {
                                    final sel = s == _selectedSeason;
                                    return GestureDetector(
                                      onTap: () => setState(() => _selectedSeason = s),
                                      child: Container(
                                        margin: const EdgeInsets.only(right: 8),
                                        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
                                        decoration: BoxDecoration(
                                          color: sel ? const Color(0xFF5A8AEF) : const Color(0xFF12121a),
                                          borderRadius: BorderRadius.circular(20),
                                          border: Border.all(
                                              color: sel ? const Color(0xFF5A8AEF) : const Color(0xFF2a2a35)),
                                        ),
                                        child: Text('Season $s', style: TextStyle(
                                          color: sel ? Colors.white : const Color(0xFFB0B0C0),
                                          fontSize: 12,
                                          fontWeight: sel ? FontWeight.w600 : FontWeight.normal,
                                        )),
                                      ),
                                    );
                                  }).toList(),
                                ),
                              ),

                            // Episode list
                            Expanded(
                              child: ListView.builder(
                                padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 4),
                                itemCount: (_episodesBySeason[_selectedSeason] ?? []).length,
                                itemBuilder: (context, i) {
                                  final ep = (_episodesBySeason[_selectedSeason]!)[i];
                                  return _EpisodeTile(
                                    episode: ep,
                                    onPlay: () {
                                      Navigator.of(context).pop();
                                      Navigator.of(context).push(MaterialPageRoute(
                                        fullscreenDialog: true,
                                        builder: (_) => Scaffold(
                                          backgroundColor: Colors.black,
                                          body: HlsPlayerWidget(
                                            streamUrl:   ep.streamUrl,
                                            channelName: '${series.name} S${ep.season}E${ep.episodeNum}${ep.title.isNotEmpty ? " — ${ep.title}" : ""}',
                                            onClose:     () => Navigator.of(context).pop(),
                                            isLive:      false,
                                          ),
                                        ),
                                      ));
                                    },
                                  );
                                },
                              ),
                            ),
                          ]),
          ),
        ]),
      ),
    );
  }
}

class _EpisodeTile extends StatelessWidget {
  final Episode episode;
  final VoidCallback onPlay;
  const _EpisodeTile({required this.episode, required this.onPlay});

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onPlay,
      borderRadius: BorderRadius.circular(8),
      child: Container(
        margin: const EdgeInsets.symmetric(vertical: 3),
        padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
        decoration: BoxDecoration(
          color: const Color(0xFF12121a),
          borderRadius: BorderRadius.circular(8),
        ),
        child: Row(children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: const Color(0xFF5A8AEF).withOpacity(0.15),
              borderRadius: BorderRadius.circular(6),
            ),
            child: const Icon(Icons.play_arrow, color: Color(0xFF5A8AEF), size: 20),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(
                episode.title.isNotEmpty
                    ? 'E${episode.episodeNum} — ${episode.title}'
                    : 'Episode ${episode.episodeNum}',
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(color: Color(0xFFE8E8E8), fontSize: 13),
              ),
              if (episode.plot.isNotEmpty)
                Text(episode.plot, maxLines: 1, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: Color(0xFF777788), fontSize: 11)),
            ]),
          ),
          if (episode.duration.isNotEmpty)
            Text(episode.duration,
                style: const TextStyle(color: Color(0xFF555566), fontSize: 11)),
        ]),
      ),
    );
  }
}

// ── Error view ────────────────────────────────────────────────────────────────

class _ErrView extends StatelessWidget {
  final String message;
  final VoidCallback onRetry;
  const _ErrView({required this.message, required this.onRetry});

  @override
  Widget build(BuildContext context) {
    return Center(child: Padding(
      padding: const EdgeInsets.all(32),
      child: Column(mainAxisSize: MainAxisSize.min, children: [
        const Icon(Icons.error_outline, color: Color(0xFF8B3030), size: 48),
        const SizedBox(height: 16),
        Text(message, textAlign: TextAlign.center,
            style: const TextStyle(color: Color(0xFFB0B0C0))),
        const SizedBox(height: 20),
        ElevatedButton.icon(onPressed: onRetry,
            icon: const Icon(Icons.refresh), label: const Text('Retry')),
      ]),
    ));
  }
}
