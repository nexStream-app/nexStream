import 'dart:async';
import 'dart:convert';
import 'package:http/http.dart' as http;

// ── Live channels ─────────────────────────────────────────────────────────────

class Channel {
  final String id;
  final String name;
  final String icon;
  final String categoryId;
  final String category;
  final String streamUrl;

  const Channel({
    required this.id,
    required this.name,
    required this.icon,
    required this.categoryId,
    required this.category,
    required this.streamUrl,
  });

  factory Channel.fromJson(Map<String, dynamic> j) => Channel(
        id:         j['id']          as String? ?? '',
        name:       j['name']        as String? ?? '',
        icon:       j['icon']        as String? ?? '',
        categoryId: j['category_id'] as String? ?? '',
        category:   j['category']    as String? ?? '',
        streamUrl:  j['stream_url']  as String? ?? '',
      );
}

class Category {
  final String id;
  final String name;

  const Category({required this.id, required this.name});

  factory Category.fromJson(Map<String, dynamic> j) => Category(
        id:   j['id']   as String? ?? '',
        name: j['name'] as String? ?? '',
      );
}

class ChannelListResult {
  final List<Channel> channels;
  final List<Category> categories;
  final String? error;

  const ChannelListResult({
    this.channels = const [],
    this.categories = const [],
    this.error,
  });
}

class EpgEntry {
  final String title;
  final int startTimestamp;
  final int stopTimestamp;

  const EpgEntry({
    required this.title,
    required this.startTimestamp,
    required this.stopTimestamp,
  });

  double get progress {
    final now = DateTime.now().millisecondsSinceEpoch ~/ 1000;
    if (stopTimestamp <= startTimestamp) return 0;
    return ((now - startTimestamp) / (stopTimestamp - startTimestamp))
        .clamp(0.0, 1.0);
  }

  factory EpgEntry.fromJson(Map<String, dynamic> j) => EpgEntry(
        title:          j['title'] as String? ?? '',
        startTimestamp: j['start'] as int?    ?? 0,
        stopTimestamp:  j['stop']  as int?    ?? 0,
      );
}

// ── Movies ────────────────────────────────────────────────────────────────────

class Movie {
  final String id;
  final String name;
  final String icon;
  final String categoryId;
  final String plot;
  final String rating;
  final String year;
  final String duration;
  final String streamUrl;

  const Movie({
    required this.id,
    required this.name,
    required this.icon,
    required this.categoryId,
    required this.plot,
    required this.rating,
    required this.year,
    required this.duration,
    required this.streamUrl,
  });

  factory Movie.fromJson(Map<String, dynamic> j) => Movie(
        id:         j['id']          as String? ?? '',
        name:       j['name']        as String? ?? '',
        icon:       j['icon']        as String? ?? '',
        categoryId: j['category_id'] as String? ?? '',
        plot:       j['plot']        as String? ?? '',
        rating:     j['rating']      as String? ?? '',
        year:       j['year']        as String? ?? '',
        duration:   j['duration']    as String? ?? '',
        streamUrl:  j['stream_url']  as String? ?? '',
      );
}

class MovieListResult {
  final List<Movie> movies;
  final List<Category> categories;
  final String? error;

  const MovieListResult({
    this.movies = const [],
    this.categories = const [],
    this.error,
  });
}

// ── Series ────────────────────────────────────────────────────────────────────

class Series {
  final String id;
  final String name;
  final String cover;
  final String categoryId;
  final String plot;
  final String rating;
  final String year;

  const Series({
    required this.id,
    required this.name,
    required this.cover,
    required this.categoryId,
    required this.plot,
    required this.rating,
    required this.year,
  });

  factory Series.fromJson(Map<String, dynamic> j) => Series(
        id:         j['id']          as String? ?? '',
        name:       j['name']        as String? ?? '',
        cover:      j['cover']       as String? ?? '',
        categoryId: j['category_id'] as String? ?? '',
        plot:       j['plot']        as String? ?? '',
        rating:     j['rating']      as String? ?? '',
        year:       j['year']        as String? ?? '',
      );
}

class SeriesListResult {
  final List<Series> series;
  final List<Category> categories;
  final String? error;

  const SeriesListResult({
    this.series = const [],
    this.categories = const [],
    this.error,
  });
}

class Episode {
  final String id;
  final String title;
  final String season;
  final String episodeNum;
  final String plot;
  final String duration;
  final String streamUrl;

  const Episode({
    required this.id,
    required this.title,
    required this.season,
    required this.episodeNum,
    required this.plot,
    required this.duration,
    required this.streamUrl,
  });

  factory Episode.fromJson(Map<String, dynamic> j) => Episode(
        id:         j['id'].toString(),
        title:      j['title']              as String? ?? '',
        season:     j['season'].toString(),
        episodeNum: j['episode_num'].toString(),
        plot:       j['plot']               as String? ?? '',
        duration:   j['duration']           as String? ?? '',
        streamUrl:  j['stream_url']         as String? ?? '',
      );
}

class SeriesInfoResult {
  final Map<String, dynamic>? info;
  final Map<String, List<Episode>> episodesByseason;
  final String? error;

  const SeriesInfoResult({
    this.info,
    this.episodesByseason = const {},
    this.error,
  });
}

// ── Service ───────────────────────────────────────────────────────────────────

class ChannelService {
  static const _baseUrl = 'https://nexstream.uk/api';

  Future<ChannelListResult> fetchChannels({String? categoryId}) async {
    try {
      final uri = Uri.parse('$_baseUrl/web_channels.php').replace(
        queryParameters: categoryId != null ? {'category': categoryId} : null,
      );
      final response = await http.get(uri).timeout(const Duration(seconds: 45));
      final body = jsonDecode(response.body) as Map<String, dynamic>;

      if (response.statusCode == 200) {
        return ChannelListResult(
          categories: ((body['categories'] as List?) ?? [])
              .map((c) => Category.fromJson(c as Map<String, dynamic>)).toList(),
          channels: ((body['channels'] as List?) ?? [])
              .map((c) => Channel.fromJson(c as Map<String, dynamic>)).toList(),
        );
      }
      if (response.statusCode == 401) return const ChannelListResult(error: 'SESSION_EXPIRED');
      return ChannelListResult(error: body['error'] as String? ?? 'Failed to load channels.');
    } catch (_) {
      return const ChannelListResult(error: 'No internet connection.');
    }
  }

  Future<Map<String, EpgEntry>> fetchEpg(List<String> ids) async {
    if (ids.isEmpty) return {};
    final result = <String, EpgEntry>{};
    for (var i = 0; i < ids.length; i += 100) {
      final chunk = ids.skip(i).take(100).join(',');
      try {
        final uri = Uri.parse('$_baseUrl/web_epg.php')
            .replace(queryParameters: {'ids': chunk});
        final response = await http.get(uri).timeout(const Duration(seconds: 30));
        if (response.statusCode == 200) {
          final body = jsonDecode(response.body);
          if (body is Map) {
            body.forEach((id, data) {
              if (data is Map<String, dynamic>) {
                result[id as String] = EpgEntry.fromJson(data);
              }
            });
          }
        }
      } catch (_) {}
    }
    return result;
  }

  Future<MovieListResult> fetchMovies({String? categoryId}) async {
    try {
      final uri = Uri.parse('$_baseUrl/web_movies.php').replace(
        queryParameters: categoryId != null ? {'category': categoryId} : null,
      );
      final response = await http.get(uri).timeout(const Duration(seconds: 60));
      if (response.statusCode == 401) return const MovieListResult(error: 'SESSION_EXPIRED');

      Map<String, dynamic> body;
      try {
        body = jsonDecode(response.body) as Map<String, dynamic>;
      } catch (_) {
        return MovieListResult(
          error: response.statusCode >= 500
              ? 'Server error — your movie library may be too large to load at once. Try selecting a category.'
              : 'Unexpected response from server (${response.statusCode}).',
        );
      }

      if (response.statusCode == 200) {
        return MovieListResult(
          categories: ((body['categories'] as List?) ?? [])
              .map((c) => Category.fromJson(c as Map<String, dynamic>)).toList(),
          movies: ((body['movies'] as List?) ?? [])
              .map((m) => Movie.fromJson(m as Map<String, dynamic>)).toList(),
        );
      }
      return MovieListResult(error: body['error'] as String? ?? 'Failed to load movies.');
    } on TimeoutException {
      return const MovieListResult(error: 'Request timed out — your movie library may be very large. Try selecting a category first.');
    } catch (_) {
      return const MovieListResult(error: 'No internet connection.');
    }
  }

  Future<SeriesListResult> fetchSeries({String? categoryId}) async {
    try {
      final uri = Uri.parse('$_baseUrl/web_series.php').replace(
        queryParameters: categoryId != null ? {'category': categoryId} : null,
      );
      final response = await http.get(uri).timeout(const Duration(seconds: 60));
      if (response.statusCode == 401) return const SeriesListResult(error: 'SESSION_EXPIRED');

      Map<String, dynamic> body;
      try {
        body = jsonDecode(response.body) as Map<String, dynamic>;
      } catch (_) {
        return SeriesListResult(
          error: response.statusCode >= 500
              ? 'Server error — your series library may be too large to load at once. Try selecting a category.'
              : 'Unexpected response from server (${response.statusCode}).',
        );
      }

      if (response.statusCode == 200) {
        return SeriesListResult(
          categories: ((body['categories'] as List?) ?? [])
              .map((c) => Category.fromJson(c as Map<String, dynamic>)).toList(),
          series: ((body['series'] as List?) ?? [])
              .map((s) => Series.fromJson(s as Map<String, dynamic>)).toList(),
        );
      }
      return SeriesListResult(error: body['error'] as String? ?? 'Failed to load series.');
    } on TimeoutException {
      return const SeriesListResult(error: 'Request timed out — your series library may be very large. Try selecting a category first.');
    } catch (_) {
      return const SeriesListResult(error: 'No internet connection.');
    }
  }

  Future<SeriesInfoResult> fetchSeriesInfo(String seriesId) async {
    try {
      final uri = Uri.parse('$_baseUrl/web_series_info.php')
          .replace(queryParameters: {'series_id': seriesId});
      final response = await http.get(uri).timeout(const Duration(seconds: 30));
      final body = jsonDecode(response.body) as Map<String, dynamic>;

      if (response.statusCode != 200) {
        return SeriesInfoResult(error: body['error'] as String? ?? 'Failed to load series info.');
      }

      final rawEpisodes = body['episodes'] as Map<String, dynamic>? ?? {};
      final episodesBySeason = <String, List<Episode>>{};
      rawEpisodes.forEach((season, eps) {
        if (eps is List) {
          episodesBySeason[season] = eps
              .map((e) => Episode.fromJson(e as Map<String, dynamic>))
              .toList();
        }
      });

      return SeriesInfoResult(
        info: body['info'] as Map<String, dynamic>?,
        episodesByseason: episodesBySeason,
      );
    } catch (_) {
      return const SeriesInfoResult(error: 'No internet connection.');
    }
  }
}
