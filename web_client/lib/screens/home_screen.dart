// ignore: avoid_web_libraries_in_flutter
import 'dart:html' as html;
import 'package:flutter/material.dart';
import 'package:google_fonts/google_fonts.dart';
import '../services/channel_service.dart';
import 'hls_player_widget.dart';

class HomeScreen extends StatefulWidget {
  final String email;

  const HomeScreen({super.key, required this.email});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final _channelService = ChannelService();

  List<Channel>  _allChannels = [];
  List<Category> _categories  = [];
  List<Channel>  _filtered    = [];
  Map<String, EpgEntry> _epg  = {};
  String? _selectedCategoryId;
  String  _search  = '';
  bool    _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadChannels();
  }

  Future<void> _loadChannels() async {
    setState(() { _loading = true; _error = null; });
    final result = await _channelService.fetchChannels();
    if (!mounted) return;
    if (result.error == 'SESSION_EXPIRED') { _signOut(); return; }
    setState(() {
      _loading     = false;
      _error       = result.error;
      _allChannels = result.channels;
      _categories  = result.categories;
      _filtered    = result.channels;
    });
    // Load EPG lazily after channels are shown
    if (result.error == null && result.channels.isNotEmpty) {
      _loadEpg(result.channels);
    }
  }

  Future<void> _loadEpg(List<Channel> channels) async {
    final ids = channels.map((c) => c.id).toList();
    final epg = await _channelService.fetchEpg(ids);
    if (!mounted) return;
    setState(() => _epg = epg);
  }

  void _applyFilter() {
    setState(() {
      _filtered = _allChannels.where((c) {
        final matchCat    = _selectedCategoryId == null || c.categoryId == _selectedCategoryId;
        final matchSearch = _search.isEmpty || c.name.toLowerCase().contains(_search.toLowerCase());
        return matchCat && matchSearch;
      }).toList();
    });
  }

  void _signOut() {
    html.window.location.href = 'https://nexstream.uk/logout.php';
  }

  @override
  Widget build(BuildContext context) {
    final isWide = MediaQuery.of(context).size.width > 700;

    return Scaffold(
      backgroundColor: const Color(0xFF0f0f13),
      appBar: AppBar(
        backgroundColor: const Color(0xFF1a1a22),
        elevation: 0,
        title: RichText(
          text: TextSpan(
            style: GoogleFonts.exo2(fontSize: 20, fontWeight: FontWeight.w800),
            children: const [
              TextSpan(text: 'nex',    style: TextStyle(color: Color(0xFFE8E8E8))),
              TextSpan(text: 'Stream', style: TextStyle(color: Color(0xFF5A8AEF))),
            ],
          ),
        ),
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
                    hintText: 'Search channels…',
                    hintStyle: const TextStyle(color: Color(0xFF555566), fontSize: 13),
                    prefixIcon: const Icon(Icons.search, color: Color(0xFF5A8AEF), size: 18),
                    contentPadding: const EdgeInsets.symmetric(vertical: 0),
                    filled: true,
                    fillColor: const Color(0xFF12121a),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(8),
                      borderSide: const BorderSide(color: Color(0xFF2a2a35)),
                    ),
                    enabledBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(8),
                      borderSide: const BorderSide(color: Color(0xFF2a2a35)),
                    ),
                    focusedBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(8),
                      borderSide: const BorderSide(color: Color(0xFF5A8AEF)),
                    ),
                  ),
                ),
              ),
            ),
          IconButton(
            icon: const Icon(Icons.logout, color: Color(0xFF888888)),
            tooltip: 'Sign out',
            onPressed: _signOut,
          ),
        ],
      ),
      body: _loading
          ? const Center(child: CircularProgressIndicator(color: Color(0xFF5A8AEF)))
          : _error != null
              ? _ErrorView(message: _error!, onRetry: _loadChannels)
              : isWide
                  ? Row(children: [
                      _CategorySidebar(
                        categories: _categories,
                        selected: _selectedCategoryId,
                        onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                      ),
                      Expanded(child: _ChannelGrid(channels: _filtered, epg: _epg)),
                    ])
                  : Column(children: [
                      _CategoryChips(
                        categories: _categories,
                        selected: _selectedCategoryId,
                        onSelect: (id) { _selectedCategoryId = id; _applyFilter(); },
                      ),
                      Expanded(child: _ChannelGrid(channels: _filtered, epg: _epg)),
                    ]),
    );
  }
}

// ── Category sidebar (wide screens) ──────────────────────────────────────────

class _CategorySidebar extends StatelessWidget {
  final List<Category> categories;
  final String? selected;
  final ValueChanged<String?> onSelect;

  const _CategorySidebar({required this.categories, required this.selected, required this.onSelect});

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 200,
      child: Container(
        color: const Color(0xFF12121a),
        child: ListView(
          children: [
            _SidebarItem(label: 'All Channels', id: null, selected: selected == null, onTap: onSelect),
            ...categories.map((c) => _SidebarItem(label: c.name, id: c.id, selected: selected == c.id, onTap: onSelect)),
          ],
        ),
      ),
    );
  }
}

class _SidebarItem extends StatelessWidget {
  final String label;
  final String? id;
  final bool selected;
  final ValueChanged<String?> onTap;

  const _SidebarItem({required this.label, required this.id, required this.selected, required this.onTap});

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: () => onTap(id),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 11),
        decoration: BoxDecoration(
          color: selected ? const Color(0xFF5A8AEF).withOpacity(0.15) : Colors.transparent,
          border: Border(left: BorderSide(color: selected ? const Color(0xFF5A8AEF) : Colors.transparent, width: 3)),
        ),
        child: Text(
          label,
          maxLines: 1,
          overflow: TextOverflow.ellipsis,
          style: TextStyle(
            color: selected ? const Color(0xFF5A8AEF) : const Color(0xFFB0B0C0),
            fontSize: 13,
            fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
          ),
        ),
      ),
    );
  }
}

// ── Category chips (narrow screens) ──────────────────────────────────────────

class _CategoryChips extends StatelessWidget {
  final List<Category> categories;
  final String? selected;
  final ValueChanged<String?> onSelect;

  const _CategoryChips({required this.categories, required this.selected, required this.onSelect});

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
        child: Text(
          label,
          style: TextStyle(
            color: selected ? Colors.white : const Color(0xFFB0B0C0),
            fontSize: 12,
            fontWeight: selected ? FontWeight.w600 : FontWeight.normal,
          ),
        ),
      ),
    );
  }
}

// ── Channel grid ──────────────────────────────────────────────────────────────

class _ChannelGrid extends StatelessWidget {
  final List<Channel> channels;
  final Map<String, EpgEntry> epg;

  const _ChannelGrid({required this.channels, required this.epg});

  @override
  Widget build(BuildContext context) {
    if (channels.isEmpty) {
      return const Center(
        child: Text('No channels found', style: TextStyle(color: Color(0xFF555566))),
      );
    }

    final width      = MediaQuery.of(context).size.width;
    final crossCount = (width / 160).floor().clamp(2, 8);

    return GridView.builder(
      padding: const EdgeInsets.all(12),
      gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
        crossAxisCount: crossCount,
        crossAxisSpacing: 10,
        mainAxisSpacing: 10,
        childAspectRatio: 0.78,
      ),
      itemCount: channels.length,
      itemBuilder: (context, i) =>
          _ChannelTile(channel: channels[i], epg: epg[channels[i].id]),
    );
  }
}

class _ChannelTile extends StatelessWidget {
  final Channel  channel;
  final EpgEntry? epg;

  const _ChannelTile({required this.channel, this.epg});

  @override
  Widget build(BuildContext context) {
    return Material(
      color: const Color(0xFF1a1a22),
      borderRadius: BorderRadius.circular(10),
      child: InkWell(
        borderRadius: BorderRadius.circular(10),
        onTap: () {
          Navigator.of(context).push(MaterialPageRoute(
            fullscreenDialog: true,
            builder: (_) => _PlayerPage(channel: channel),
          ));
        },
        child: ClipRRect(
          borderRadius: BorderRadius.circular(10),
          child: Column(
            children: [
              // Logo + name
              Expanded(
                child: Padding(
                  padding: const EdgeInsets.fromLTRB(8, 8, 8, 4),
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    children: [
                      Expanded(
                        child: channel.icon.isNotEmpty
                            ? Image.network(
                                channel.icon,
                                fit: BoxFit.contain,
                                errorBuilder: (_, __, ___) =>
                                    const Icon(Icons.live_tv, color: Color(0xFF5A8AEF), size: 36),
                              )
                            : const Icon(Icons.live_tv, color: Color(0xFF5A8AEF), size: 36),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        channel.name,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        textAlign: TextAlign.center,
                        style: const TextStyle(
                            color: Color(0xFFE8E8E8), fontSize: 11, height: 1.3),
                      ),
                      // Now-playing programme title
                      if (epg != null && epg!.title.isNotEmpty) ...[
                        const SizedBox(height: 3),
                        Text(
                          epg!.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          textAlign: TextAlign.center,
                          style: const TextStyle(
                              color: Color(0xFF888899), fontSize: 9, height: 1.2),
                        ),
                      ],
                    ],
                  ),
                ),
              ),
              // Progress bar for current programme
              if (epg != null)
                SizedBox(
                  height: 3,
                  child: LinearProgressIndicator(
                    value: epg!.progress,
                    backgroundColor: const Color(0xFF2a2a35),
                    valueColor:
                        const AlwaysStoppedAnimation<Color>(Color(0xFF5A8AEF)),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

// ── Full-screen player page ───────────────────────────────────────────────────

class _PlayerPage extends StatelessWidget {
  final Channel channel;
  const _PlayerPage({required this.channel});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: Colors.black,
      body: HlsPlayerWidget(
        streamUrl:   channel.streamUrl,
        channelName: channel.name,
        onClose:     () => Navigator.of(context).pop(),
      ),
    );
  }
}

// ── Error view ────────────────────────────────────────────────────────────────

class _ErrorView extends StatelessWidget {
  final String message;
  final VoidCallback onRetry;

  const _ErrorView({required this.message, required this.onRetry});

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.all(32),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          const Icon(Icons.error_outline, color: Color(0xFF8B3030), size: 48),
          const SizedBox(height: 16),
          Text(message, textAlign: TextAlign.center,
              style: const TextStyle(color: Color(0xFFB0B0C0))),
          const SizedBox(height: 20),
          ElevatedButton.icon(
            onPressed: onRetry,
            icon: const Icon(Icons.refresh),
            label: const Text('Retry'),
          ),
        ]),
      ),
    );
  }
}
