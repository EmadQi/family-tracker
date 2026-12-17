// ينسخ ملفات الويب (اللي في جذر المستودع ويستخدمها GitHub Pages) إلى www/ عشان Capacitor يحطها في APK.
// نفس الملفات بالضبط: ما فيه نسخة ثانية من الكود. الاستخدام: npm run www
import { cpSync, rmSync, mkdirSync, existsSync } from 'node:fs';

const FILES = ['index.html', 'app.js', 'analytics.js', 'native.js', 'styles.css', 'manifest.webmanifest', 'version.json', 'icons', 'fonts'];
rmSync('www', { recursive: true, force: true });
mkdirSync('www');
for (const f of FILES) {
  if (!existsSync(f)) throw new Error(`ناقص ${f}`);
  cpSync(f, `www/${f}`, { recursive: true });
}
console.log('www جاهزة:', FILES.join('، '));
