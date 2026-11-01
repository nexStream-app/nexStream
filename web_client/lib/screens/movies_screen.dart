import 'package:flutter/material.dart';
import '../services/channel_service.dart';
import 'hls_player_widget.dart';

class MoviesScreen extends StatefulWidget {
  const MoviesScreen({super.key});

  @override
  State<MoviesScreen> createState() => _MoviesScreenState();
}

class _MoviesScreenState extends State<MoviesScreen> {
  final _service = ChannelService();

  List<Movie>    _all        = [];
  List<Movie>    _filtered   = [];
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
    final result = await _service.fetchMovies();
    if (!mounted) return;
    setState(() {
      _loading    = false;
      _error      = result.error;
      _all        = result.movies;
      _categories = result.categories;
      _filtered   = result.movies;
    });
  }

  void _applyFilter() {
    setState(() {
      _filtered = _all.where((m) {
        final matchCat    = _selectedCategoryId == null || m.categoryId == _selectedCategoryId;
        final matchSearch = _search.isEmpty || m.name.toLowerCase().contains(_search.toLowerCase());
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
        title: const Text('Movies',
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
                    hintText: 'Search movies…',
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
                  ? const Center(child: Text('No movies found', style: TextStyle(color: Color(0xFF555566))))
                  : isWide
                      ? Row(children: [
                          _Sidebar(
                            categories: _categories,
                            selected: _selectedCategoryId,
                            onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                          ),
                          Expanded(child: _MovieGrid(movies: _filtered)),
                        ])
                      : Column(children: [
                          _Chips(
                            categories: _categories,
                            selected: _selectedCategoryId,
                            onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                          ),
                          Expanded(child: _MovieGrid(movies: _filtered)),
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
          _SideItem(label: 'All Movies', id: null, selected: selected == null, onTap: onSelect),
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

class _MovieGrid extends StatelessWidget {
  final List<Movie> movies;
  const _MovieGrid({required this.movies});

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
      itemCount: movies.length,
      itemBuilder: (context, i) => _MovieTile(movie: movies[i]),
    );
  }
}

class _MovieTile extends StatelessWidget {
  final Movie movie;
  const _MovieTile({required this.movie});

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
                child: movie.icon.isNotEmpty
                    ? Image.network(movie.icon, fit: BoxFit.cover,
                        errorBuilder: (_, __, ___) => _PosterPlaceholder(name: movie.name))
                    : _PosterPlaceholder(name: movie.name),
              ),
              Padding(
                padding: const EdgeInsets.all(6),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Text(movie.name, maxLines: 2, overflow: TextOverflow.ellipsis,
                      style: const TextStyle(color: Color(0xFFE8E8E8), fontSize: 11, height: 1.3)),
                  if (movie.year.isNotEmpty)
                    Text(movie.year,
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
      builder: (_) => _MovieDetail(movie: movie),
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
        const Icon(Icons.movie, color: Color(0xFF333344), size: 40),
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

// ── Movie detail dialog ───────────────────────────────────────────────────────

class _MovieDetail extends StatelessWidget {
  final Movie movie;
  const _MovieDetail({required this.movie});

  @override
  Widget build(BuildContext context) {
    return Dialog(
      backgroundColor: const Color(0xFF1a1a22),
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: 480),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          // Poster
          if (movie.icon.isNotEmpty)
            ClipRRect(
              borderRadius: const BorderRadius.vertical(top: Radius.circular(12)),
              child: AspectRatio(
                aspectRatio: 16 / 9,
                child: Image.network(movie.icon, fit: BoxFit.cover,
                    errorBuilder: (_, __, ___) => Container(
                      color: const Color(0xFF12121a),
                      child: const Icon(Icons.movie, color: Color(0xFF333344), size: 48),
                    )),
              ),
            ),
          Padding(
            padding: const EdgeInsets.all(16),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Row(children: [
                Expanded(child: Text(movie.name,
                    style: const TextStyle(color: Color(0xFFE8E8E8),
                        fontSize: 16, fontWeight: FontWeight.w700))),
                IconButton(icon: const Icon(Icons.close, color: Color(0xFF888888)),
                    onPressed: () => Navigator.of(context).pop()),
              ]),
              Row(children: [
                if (movie.year.isNotEmpty)
                  Text(movie.year,
                      style: const TextStyle(color: Color(0xFF666677), fontSize: 12)),
                if (movie.year.isNotEmpty && movie.rating.isNotEmpty)
                  const Text('  ·  ',
                      style: TextStyle(color: Color(0xFF444455), fontSize: 12)),
                if (movie.rating.isNotEmpty)
                  Row(mainAxisSize: MainAxisSize.min, children: [
                    const Icon(Icons.star, color: Color(0xFFFFBB33), size: 14),
                    const SizedBox(width: 3),
                    Text(movie.rating,
                        style: const TextStyle(color: Color(0xFFB0B0C0), fontSize: 12)),
                  ]),
                if (movie.duration.isNotEmpty) ...[
                  const Text('  ·  ',
                      style: TextStyle(color: Color(0xFF444455), fontSize: 12)),
                  Text(movie.duration,
                      style: const TextStyle(color: Color(0xFF666677), fontSize: 12)),
                ],
              ]),
              if (movie.plot.isNotEmpty) ...[
                const SizedBox(height: 10),
                Text(movie.plot, maxLines: 5, overflow: TextOverflow.ellipsis,
                    style: const TextStyle(color: Color(0xFFB0B0C0), fontSize: 13, height: 1.5)),
              ],
              const SizedBox(height: 16),
              SizedBox(
                width: double.infinity,
                child: ElevatedButton.icon(
                  style: ElevatedButton.styleFrom(
                    backgroundColor: const Color(0xFF5A8AEF),
                    padding: const EdgeInsets.symmetric(vertical: 14),
                    shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(8)),
                  ),
                  icon: const Icon(Icons.play_arrow, color: Colors.white),
                  label: const Text('Play', style: TextStyle(color: Colors.white, fontSize: 15)),
                  onPressed: () {
                    Navigator.of(context).pop();
                    Navigator.of(context).push(MaterialPageRoute(
                      fullscreenDialog: true,
                      builder: (_) => Scaffold(
                        backgroundColor: Colors.black,
                        body: HlsPlayerWidget(
                          streamUrl:   movie.streamUrl,
                          channelName: movie.name,
                          onClose:     () => Navigator.of(context).pop(),
                          isLive:      false,
                        ),
                      ),
                    ));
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
