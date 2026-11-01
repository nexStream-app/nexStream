// ignore_for_file: avoid_web_libraries_in_flutter, deprecated_member_use
import 'dart:html' as html;
import 'dart:js' as js;
import 'dart:ui_web' as ui_web;
import 'package:flutter/material.dart';

class HlsPlayerWidget extends StatefulWidget {
  final String streamUrl;
  final String channelName;
  final VoidCallback onClose;
  final bool isLive;

  const HlsPlayerWidget({
    super.key,
    required this.streamUrl,
    required this.channelName,
    required this.onClose,
    this.isLive = true,
  });

  @override
  State<HlsPlayerWidget> createState() => _HlsPlayerWidgetState();
}

class _HlsPlayerWidgetState extends State<HlsPlayerWidget> {
  late final String _viewId;

  @override
  void initState() {
    super.initState();
    _viewId = 'player-${DateTime.now().microsecondsSinceEpoch}';
    final onClose = widget.onClose;
    final name    = widget.channelName;
    final url     = widget.streamUrl;
    final isLive  = widget.isLive;

    ui_web.platformViewRegistry.registerViewFactory(_viewId, (int id) {
      final container = html.DivElement()
        ..style.cssText =
            'position:relative;width:100%;height:100%;background:#000;overflow:hidden;font-family:system-ui,sans-serif;';

      final video = html.VideoElement()
        ..autoplay = true
        ..style.cssText =
            'position:absolute;inset:0;width:100%;height:100%;object-fit:contain;';

      if (!isLive) {
        // Show native controls for VOD (seeking, volume, etc.)
        video.controls = true;
      }

      final errorDiv = html.DivElement()
        ..style.cssText = '''
          display:none;
          position:absolute;inset:0;z-index:20;
          background:rgba(0,0,0,.85);
          color:#EF5A5A;
          padding:24px;overflow:auto;box-sizing:border-box;
          font-size:13px;line-height:1.5;
          white-space:pre-wrap;word-break:break-all;
        ''';

      void showError(String msg) {
        errorDiv..text = msg..style.display = 'block';
      }

      // Top overlay: channel name + close button
      final topBar = html.DivElement()
        ..style.cssText = '''
          position:absolute;top:0;left:0;right:0;z-index:30;
          background:linear-gradient(to bottom,rgba(0,0,0,.8) 0%,transparent 100%);
          display:flex;align-items:center;
          padding:44px 8px 28px 16px;box-sizing:border-box;
        ''';

      final title = html.SpanElement()
        ..text = name
        ..style.cssText =
            'color:#fff;font-size:16px;font-weight:600;flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;';

      final closeBtn = html.ButtonElement()
        ..innerHtml = '''
          <svg xmlns="http://www.w3.org/2000/svg" width="28" height="28" viewBox="0 0 24 24"
               fill="none" stroke="white" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <line x1="18" y1="6" x2="6" y2="18"/><line x1="6" y1="6" x2="18" y2="18"/>
          </svg>'''
        ..style.cssText =
            'background:none;border:none;cursor:pointer;padding:8px;display:flex;align-items:center;flex-shrink:0;';

      closeBtn.onClick.listen((_) => onClose());
      topBar.children.addAll([title, closeBtn]);
      container.children.addAll([video, errorDiv, topBar]);

      // ── VOD: native <video> via proxy ───────────────────────────────────────
      if (!isLive) {
        video.src = url;
        video.play().catchError((_) {});
        return container;
      }

      // ── Live: mpegts.js ─────────────────────────────────────────────────────
      final mpegts = js.context['mpegts'];
      if (mpegts == null) {
        showError('ERROR: mpegts.js not loaded.\nCheck index.html CDN script.\nURL: $url');
        return container;
      }

      final mpegtsObj = js.JsObject.fromBrowserObject(mpegts);
      final features  = js.JsObject.fromBrowserObject(
          mpegtsObj.callMethod('getFeatureList', []));

      if (features['mseLivePlayback'] != true) {
        showError('ERROR: MSE not supported in this browser.\nURL: $url');
        return container;
      }

      final player = js.JsObject.fromBrowserObject(
        mpegtsObj.callMethod('createPlayer', [
          js.JsObject.jsify({'type': 'mpegts', 'isLive': true, 'url': url}),
          js.JsObject.jsify({
            'enableWorker':                 false,
            'liveBufferLatencyChasing':     true,
            'liveBufferLatencyMaxLatency':  6.0,
            'liveBufferLatencyMinRemain':   2.0,
          }),
        ]),
      );

      player.callMethod('on', [
        js.JsObject.fromBrowserObject(mpegtsObj['Events'])['ERROR'],
        js.allowInterop((dynamic type, dynamic detail, dynamic info) {
          final infoObj = js.JsObject.fromBrowserObject(info);
          showError('mpegts.js ERROR\ntype: $type\ndetail: $detail\nmsg: ${infoObj['msg'] ?? ''}\nurl: $url');
        }),
      ]);

      player.callMethod('attachMediaElement', [video]);
      player.callMethod('load', []);
      video.play().catchError((e) => showError('play() rejected: $e\nURL: $url'));

      return container;
    });
  }

  @override
  Widget build(BuildContext context) => HtmlElementView(viewType: _viewId);
}
