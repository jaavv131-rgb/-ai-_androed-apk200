import type { CatalogData } from '../types';
import raw from './catalogs.json';

export const CATALOG: CatalogData = raw as unknown as CatalogData;
