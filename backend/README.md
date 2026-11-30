# Vyora Extractor API

Java 17 service used by the native iOS app to request short-lived audio stream URLs from NewPipeExtractor. Android playback remains native and does not depend on this service.

## Run locally

```sh
cd backend
mvn spring-boot:run
```

Health check: `GET /actuator/health` is not enabled yet; use `GET /api/v1/streams/{11-character-video-id}` as an extraction smoke test.

## Deploy

Build and run the included Dockerfile on a host that supports Docker and Java 17. Set the platform's `PORT` environment variable if it supplies one. Configure the resulting HTTPS base URL in the iOS app before distributing an iOS build.

## API

- `GET /api/v1/streams/{videoId}`
- Returns a direct URL, media format, bitrate, title, artist, duration, and artwork metadata.
- Responses are marked no-store because upstream stream URLs can expire.
- Basic per-IP rate limiting is applied. Put the service behind HTTPS and a host-level abuse/rate limit before public release.

## Important

NewPipeExtractor is GPL-3.0-or-later. Review and satisfy its license obligations when distributing this backend. YouTube extraction can change or fail when upstream clients, tokens, or stream delivery methods change; successful compilation is not proof that every track can be extracted. Do not cache stream URLs long-term.
