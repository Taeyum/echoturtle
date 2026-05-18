# React + TypeScript + Vite

This template provides a minimal setup to get React working in Vite with HMR and some ESLint rules.

Currently, two official plugins are available:

- [@vitejs/plugin-react](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react) uses [Oxc](https://oxc.rs)
- [@vitejs/plugin-react-swc](https://github.com/vitejs/vite-plugin-react/blob/main/packages/plugin-react-swc) uses [SWC](https://swc.rs/)

## React Compiler

The React Compiler is not enabled on this template because of its impact on dev & build performances. To add it, see [this documentation](https://react.dev/learn/react-compiler/installation).

## Expanding the ESLint configuration

If you are developing a production application, we recommend updating the configuration to enable type-aware lint rules:

```js
export default defineConfig([
  globalIgnores(['dist']),
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      // Other configs...

      // Remove tseslint.configs.recommended and replace with this
      tseslint.configs.recommendedTypeChecked,
      // Alternatively, use this for stricter rules
      tseslint.configs.strictTypeChecked,
      // Optionally, add this for stylistic rules
      tseslint.configs.stylisticTypeChecked,

      // Other configs...
    ],
    languageOptions: {
      parserOptions: {
        project: ['./tsconfig.node.json', './tsconfig.app.json'],
        tsconfigRootDir: import.meta.dirname,
      },
      // other options...
    },
  },
])
```

You can also install [eslint-plugin-react-x](https://github.com/Rel1cx/eslint-react/tree/main/packages/plugins/eslint-plugin-react-x) and [eslint-plugin-react-dom](https://github.com/Rel1cx/eslint-react/tree/main/packages/plugins/eslint-plugin-react-dom) for React-specific lint rules:

```js
// eslint.config.js
import reactX from 'eslint-plugin-react-x'
import reactDom from 'eslint-plugin-react-dom'

export default defineConfig([
  globalIgnores(['dist']),
  {
    files: ['**/*.{ts,tsx}'],
    extends: [
      // Other configs...
      // Enable lint rules for React
      reactX.configs['recommended-typescript'],
      // Enable lint rules for React DOM
      reactDom.configs.recommended,
    ],
    languageOptions: {
      parserOptions: {
        project: ['./tsconfig.node.json', './tsconfig.app.json'],
        tsconfigRootDir: import.meta.dirname,
      },
      // other options...
    },
  },
])
```

## Production Deployment

Production frontend is auto-deployed via GitLab CI to the monolithic stack on Node-A.

- **Trigger**: any merge to `dev` that changes `frontend/**` produces a pipeline.
- **Build job** (`build-frontend-dev`): runs automatically — `node:20-alpine` image, `npm ci --cache /cache/npm/...`, `npm run build`. Vite env values come from the `FE_ENV_PRODUCTION` GitLab CI File Variable (public `VITE_*` only — never put private secrets here).
- **Deploy job** (`deploy-frontend-dev`): **manual** — click ▶ play in the GitLab Pipeline UI when ready. It rsyncs the built `dist/` to Node-A and invokes `~/scripts/deploy-fe.sh` for inode-safe swap + `nginx -s reload` + smoke. The SSH key from `NODE_A_SSH_KEY` is CRLF-normalized at deploy time so Windows-pasted CI variables stay safe.
- **Smoke** validates HTTP 200 + index JS/CSS hash + PWA `sw.js` integrity. Failures leave prod untouched; rollback uses the latest `~/frontend/dist.bak-*` snapshot.
- **Fallback** if the push-triggered pipeline is missing: open Pipelines → Run pipeline → branch `dev` → ▶ play `deploy-frontend-dev` manually. The BE service jobs in the same web pipeline are noise but harmless.

See issue #326 for the pipeline plan and Phase 7 throwaway scope. Detailed deploy procedure lives in the infrastructure team's `manual_dev_deploy_node_a` memo. Push trigger reliability is being monitored per merger account.
