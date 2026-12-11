# GIF support

Open the composer picker, choose **GIF**, and tap **Choose GIF from device**. Android opens its document picker. The app checks the selected bytes for GIF format and accepts files up to 8 MiB and 2048 pixels per side. The standard attachment preview lets you review the GIF before sending. The Matrix image upload path keeps the original GIF bytes and uses encrypted attachments in encrypted rooms. This path makes no GIF provider requests.

## Remote provider evaluation

- Google retired the Tenor API on 30 June 2026. [Tenor API sunset](https://support.google.com/tenor/answer/10455265?hl=en)
- GIPHY provides search and trending with an API key. Its standard integration guidance requires attribution and prohibits proxying and caching its responses or assets. Those terms conflict with the proposed proxy and offline design. [GIPHY API documentation](https://developers.giphy.com/docs/api/) · [GIPHY API terms](https://support.giphy.com/hc/en-us/articles/360028134111-GIPHY-API-Terms-of-Service)
- KLIPY provides search and trending with an API key and requires attribution. Its standard terms limit local storage to search-result thumbnails. A deployment needs permission covering the intended Matrix upload and storage before adopting this provider. [KLIPY search API](https://docs.klipy.com/gif-api/gifs-search-api) · [KLIPY API terms](https://klipy.com/support/api-terms)

A self-hosted catalogue of GIFs licensed for redistribution can support search, previews and Matrix re-upload without distributing third-party credentials. Remote search still needs endpoint configuration, informed opt-in, pagination, bounded downloads, history and cache controls.
