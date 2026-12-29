# Z Code

Bring your own API key coding app for Android. Every push to main builds an APK, published under Releases.

## Animation video (promo for X)

Home screen → **Animation video banao**: product + story idea → Script → voice (record, file or AI) → Video.
GPT writes the script from the phone; `.github/workflows/video.yml` renders it with the engine in `studio/`.

- Keys: the OpenAI key and GitHub token saved in the app. The token needs **Contents** and **Actions** read/write on this repo.
- Captions and speech alignment are English only.
- Job files go to the `video-jobs` branch and finished videos to Releases (`video-<id>`).
- Writing rules: `studio/promo/prompt.txt` (change it without a new APK).
