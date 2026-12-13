import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';

import '../api/api.dart';
import 'common.dart';

/// Shows a photo from Kalulu (public or private) or any web link.
class AppImage extends StatelessWidget {
  final String? url;
  final double? width;
  final double? height;
  final BoxFit fit;
  final Widget? fallback;
  const AppImage(this.url, {super.key, this.width, this.height, this.fit = BoxFit.cover, this.fallback});

  @override
  Widget build(BuildContext context) {
    final u = url;
    final fb = fallback ?? Icon(Icons.image_not_supported, color: Colors.grey.shade600);
    if (u == null || u.isEmpty) return SizedBox(width: width, height: height, child: Center(child: fb));
    final private = u.startsWith('/api/files/');
    return Image.network(
      Api.instance.fileUrl(u),
      width: width,
      height: height,
      fit: fit,
      headers: private ? Api.instance.authHeaders : null,
      errorBuilder: (_, __, ___) => SizedBox(width: width, height: height, child: Center(child: fb)),
    );
  }
}

/// Camera on phones; the web version can only choose a file.
ImageSource get kIsWebSafeCamera => kIsWeb ? ImageSource.gallery : ImageSource.camera;

/// Opens a photo full screen.
void showPhoto(BuildContext context, String url, {String? title}) {
  Navigator.push(
    context,
    MaterialPageRoute(
      builder: (_) => Scaffold(
        appBar: AppBar(title: Text(title ?? 'Photo')),
        body: InteractiveViewer(child: Center(child: AppImage(url, fit: BoxFit.contain))),
      ),
    ),
  );
}

/// Takes or picks a photo, shrinks it (max 1600 px, JPEG quality 75) and uploads it.
/// Returns {key, url}, or null if the user cancelled or it failed.
Future<Map<String, dynamic>?> pickAndUpload(BuildContext context, String kind, ImageSource source) async {
  XFile? file;
  try {
    file = await ImagePicker().pickImage(source: source, maxWidth: 1600, maxHeight: 1600, imageQuality: 75);
  } catch (e) {
    if (context.mounted) {
      showSnack(context,
          source == ImageSource.camera ? 'Camera not available. Choose a photo instead.' : 'Could not open photos',
          error: true);
    }
    return null;
  }
  if (file == null || !context.mounted) return null;
  final Uint8List bytes = await file.readAsBytes();
  if (!context.mounted) return null;
  return safely(context, () => Api.instance.upload(kind, bytes, file!.name.isEmpty ? 'photo.jpg' : file.name));
}

/// A photo box with "Camera" and "Gallery" buttons. Uploads straight away and reports the result.
class PhotoField extends StatefulWidget {
  final String kind;
  final String label;
  final String? initialUrl;
  final void Function(Map<String, dynamic> uploaded) onUploaded;
  const PhotoField(
      {super.key, required this.kind, required this.label, required this.onUploaded, this.initialUrl});

  @override
  State<PhotoField> createState() => _PhotoFieldState();
}

class _PhotoFieldState extends State<PhotoField> {
  late String? _url = widget.initialUrl;
  bool _busy = false;

  Future<void> _pick(ImageSource source) async {
    setState(() => _busy = true);
    final res = await pickAndUpload(context, widget.kind, source);
    if (!mounted) return;
    setState(() {
      _busy = false;
      if (res != null) _url = res['url'] as String;
    });
    if (res != null) widget.onUploaded(res);
  }

  @override
  Widget build(BuildContext context) {
    final hasPhoto = _url != null && _url!.isNotEmpty;
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(10),
        child: Row(children: [
          GestureDetector(
            onTap: hasPhoto ? () => showPhoto(context, _url!, title: widget.label) : null,
            child: ClipRRect(
              borderRadius: BorderRadius.circular(8),
              child: Container(
                width: 72,
                height: 72,
                color: kaluluSurface,
                child: _busy
                    ? const Center(child: CircularProgressIndicator())
                    : AppImage(_url, width: 72, height: 72,
                        fallback: const Icon(Icons.add_a_photo, color: kaluluOrange)),
              ),
            ),
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(widget.label, style: const TextStyle(fontWeight: FontWeight.bold)),
              Text(hasPhoto ? 'Photo added. Tap a button to change it.' : 'No photo yet',
                  style: TextStyle(color: Colors.grey.shade400, fontSize: 12)),
              Wrap(spacing: 4, children: [
                if (!kIsWeb)
                  TextButton.icon(
                    onPressed: _busy ? null : () => _pick(ImageSource.camera),
                    icon: const Icon(Icons.photo_camera, size: 18),
                    label: const Text('Camera'),
                  ),
                TextButton.icon(
                  onPressed: _busy ? null : () => _pick(ImageSource.gallery),
                  icon: const Icon(Icons.photo_library, size: 18),
                  label: Text(kIsWeb ? 'Choose photo' : 'Gallery'),
                ),
              ]),
            ]),
          ),
        ]),
      ),
    );
  }
}
