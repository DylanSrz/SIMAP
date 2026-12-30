// @ts-check
import eslint from '@eslint/js';
import eslintPluginPrettierRecommended from 'eslint-plugin-prettier/recommended';
import globals from 'globals';
import tseslint from 'typescript-eslint';

// Las capas internas solo usan imports relativos: ni NestJS, ni TypeORM, ni ninguna librería.
const sinLibrerias = {
  regex: '^[^.]',
  message: 'domain y application no dependen de librerías ni frameworks.',
};

export default tseslint.config(
  { ignores: ['eslint.config.mjs', 'dist', 'coverage'] },
  eslint.configs.recommended,
  ...tseslint.configs.recommendedTypeChecked,
  eslintPluginPrettierRecommended,
  {
    languageOptions: {
      globals: { ...globals.node, ...globals.jest },
      sourceType: 'commonjs',
      parserOptions: {
        projectService: true,
        tsconfigRootDir: import.meta.dirname,
      },
    },
  },
  {
    files: ['src/domain/**/*.ts'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            sinLibrerias,
            {
              regex: '/(application|infrastructure)(/|$)',
              message: 'domain no depende de application ni de infrastructure.',
            },
          ],
        },
      ],
    },
  },
  {
    files: ['src/application/**/*.ts'],
    rules: {
      'no-restricted-imports': [
        'error',
        {
          patterns: [
            sinLibrerias,
            {
              regex: '/infrastructure(/|$)',
              message: 'application no depende de infrastructure: usa un puerto.',
            },
          ],
        },
      ],
    },
  },
);
