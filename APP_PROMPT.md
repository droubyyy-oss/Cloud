# Add my video catalog to this app

Add a video section to this app, using the app's existing design, colors, language and navigation.
Keep everything else in the app as it is. The content comes from a JSON file on the internet.
No account or API key is needed.

## Data

Base URL: `https://raw.githubusercontent.com/droubyyy-oss/Cloud/catalog/`

### 1. The list: `catalog.json`

```json
{
  "updated": "2026-12-26T13:28:00Z",
  "items": [
    {
      "id": "b7b4b5d3461c7f95",
      "title": "Charlie Chaplin Festival",
      "type": "movie",
      "poster": "https://...",
      "year": 1938,
      "groups": ["Feature films"],
      "source": "Internet Archive",
      "details": "items/b7b4b5d3461c7f95.json"
    }
  ]
}
```

- `type` is `movie`, `series` or `live`.
- `poster` and `year` can be missing.

### 2. One title: base URL + the item's `details`

```json
{
  "id": "...", "title": "...", "type": "movie", "poster": "...", "year": 1938,
  "plot": "...", "tags": ["comedy"], "minutes": 77, "source": "Internet Archive",
  "streams": [
    { "url": "https://...mp4", "label": "Internet Archive h.264", "quality": 480, "headers": {} }
  ],
  "subtitles": [ { "url": "https://...srt", "label": "Auto-generated" } ],
  "episodes": []
}
```

- `movie` and `live` use `streams` and `subtitles`. Their `episodes` is empty.
- `series` uses `episodes`. Each one has `title`, `season`, `episode`, `minutes`, `streams` and `subtitles`.
- `streams` is sorted from best to lowest quality.
- `poster`, `year`, `plot`, `minutes`, `quality`, `season` and `episode` can be missing.

## What to build

1. **Four tabs: All, Live, Movies, Series.** All shows every item. The others filter by `type`.
   Everything appears immediately, without searching.
2. **A poster grid** in each tab with the poster and title. There can be thousands of items, so use a
   lazy or virtualized list and load images only when they are visible. Show a placeholder when a
   poster is missing or fails.
3. **An empty state** such as "Nothing here yet" for a tab without items. Live is empty for now.
4. **Search** by title within the loaded list, ignoring upper and lower case.
5. **A details screen** when an item is tapped: poster, title, year, length, plot, tags and a Play
   button. For a series, show the episodes instead, grouped by season, also as a lazy list.
   Download the details file only when this screen opens.
6. **A full screen video player**: play, pause, seek, and full screen.
   - Start with the first stream. If it fails, try the next one automatically, and show an error
     only when all of them fail.
   - Let the user choose the quality when there is more than one stream.
   - Send the stream's `headers` with the video request when they are not empty.
   - Offer the subtitles, turned off at first. They are SRT files; convert them if the player needs VTT.
   - Streams can be MP4 or HLS (`.m3u8`), so use a player that supports both.
7. **Loading and errors:** show a loading state and a Retry button. Save the last `catalog.json` on
   the device, show it at once on the next start, and refresh it in the background.

Do not hardcode titles, sources or groups. New ones appear in the JSON by themselves.

When finished, check that a movie plays, that an episode of a series plays, and that the Live tab
shows its empty state.
