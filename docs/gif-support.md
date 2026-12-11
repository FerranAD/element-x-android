# GIF support

Open the composer picker, choose **GIF**, and tap **Choose GIF from device**. Android opens its document picker. The app checks the selected bytes for GIF format and accepts files up to 8 MiB and 2048 pixels per side. The standard attachment preview lets you review the GIF before sending. The Matrix image upload path keeps the original GIF bytes and uses encrypted attachments in encrypted rooms. This path makes no GIF provider requests.

## Remote provider evaluation

- Google retired the Tenor API on 30 June 2026. [Tenor API sunset](https://support.google.com/tenor/answer/10455265?hl=en)
- GIPHY provides search and trending with an API key. Its standard integration guidance requires attribution and prohibits proxying and caching its responses or assets. Those terms conflict with the proposed proxy and offline design. [GIPHY API documentation](https://developers.giphy.com/docs/api/) · [GIPHY API terms](https://support.giphy.com/hc/en-us/articles/360028134111-GIPHY-API-Terms-of-Service)
- KLIPY provides search and trending with an API key and requires attribution. Its standard terms limit local storage to search-result thumbnails. A deployment needs permission covering the intended Matrix upload and storage before adopting this provider. [KLIPY search API](https://docs.klipy.com/gif-api/gifs-search-api) · [KLIPY API terms](https://klipy.com/support/api-terms)

## Set up an online catalogue

Use GIFs you have permission to redistribute through Matrix. Name each image after its catalogue ID, for example `waving-cat.gif`. In the same directory, create `index.json`:

```json
[
  {"id": "waving-cat", "title": "A waving cat"}
]
```

Run `python3 tools/gif/catalogue.py /path/to/index.json`. Serve its loopback listener on port 8765 through an HTTPS reverse proxy. If you publish it under a prefix such as `/catalogue/`, configure the proxy to strip that prefix before forwarding. Apply request-rate limits and avoid recording URLs or query strings in the proxy’s access logs. The catalogue returns an ordered browse list for empty queries and matches titles for searches. A compatible endpoint can implement the same contract:

- `GET /search?q=cat&cursor=24` returns JSON with `items`, an array of up to 30 objects with `id` and `title`, and an optional `next_cursor`. Cursor values are opaque to the app.
- To enable animated thumbnails, put an optional `{id}.thumb.gif` alongside the original. The catalogue advertises it with `has_thumbnail: true` in the search item and serves it at `GET /thumbnail/{id}`. Use at most 160 × 160 pixels, 90 frames, and 256 KiB. The app loads thumbnails only for visible results and honours Android’s disabled animations setting. Use **Pause GIF thumbnails** in the GIF tab to stop thumbnail downloads and playback. The choice is saved for your Matrix account.
- `GET /gif/{id}` returns the original `image/gif` bytes. IDs contain letters, digits, underscores, or hyphens. Responses must stay on the configured HTTPS host and within the app’s byte limits.

In the composer’s **GIF** tab, choose **Enable online GIFs**, enter the HTTPS base URL, then confirm. The app contacts that endpoint for searches, thumbnails, and GIFs it needs to download. The operator can see your IP address, query terms, and which thumbnails or GIFs you download. The app saves the approved URL on this device for the current Matrix account. Each account starts with online GIFs disabled. Choose **Disable online GIFs** to remove the approved URL. Adding a different endpoint requires a new confirmation. Remote results open the same Matrix attachment preview as local GIFs. Use **Favourite** on a result, then **Favourite GIFs** to see saved entries. The app keeps up to 50 titles and IDs on this device for your account and approved catalogue. Disabling online GIFs clears these favourites. Open **Recently sent GIFs** to see up to 24 GIFs sent from the approved catalogue. **Clear GIF history** removes those references. Disabling online GIFs also clears the history. After a catalogue GIF opens successfully in the attachment preview, its original bytes are cached on this device. Choose it again from favourites or recents to open the cached original without downloading it again. Android may reclaim these files. Each account has up to 32 MiB of cached GIFs. **Clear GIF cache** in favourites or recents removes the files while keeping the references. Disabling online GIFs or changing the catalogue also clears the cache.
