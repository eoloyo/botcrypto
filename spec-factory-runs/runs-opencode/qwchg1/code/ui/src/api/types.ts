export type VocabularyStatus = 'ACTIVE' | 'DEPRECATED';

/** The vocabulary object of GET /vocabularies and GET /vocabularies/{name} (D25). */
export interface Vocabulary {
  href: string;
  contentHref: string;
  name: string;
  /** Latest version number (D5). */
  version: number;
  /** Description of the latest version (D28). */
  description: string;
  /** Vocabulary status (D3). */
  status: VocabularyStatus;
  createdBy?: string;
  creationDate: string;
  lastUpdateDate: string;
}

/** The vocabulary version object (VocabularyMetadata, D26). */
export interface VocabularyVersion {
  href: string;
  contentHref: string;
  latestVersionHref?: string | null;
  name: string;
  version: number;
  description: string;
  changelog: string;
  status: VocabularyStatus;
  createdBy?: string;
  creationDate: string;
  lastUpdateDate: string;
}

export interface ValidationWarning {
  code: string;
  description: string;
  location?: string;
}

/** The 201 response body of the create operations (D10, D14). */
export interface VocabularyVersionCreated extends VocabularyVersion {
  validationWarnings: ValidationWarning[];
}

export interface CollectionPage<T> {
  page: number;
  pageSize: number;
  total: number;
  totalPages: number;
  items: T[];
  self?: string;
  first?: string;
  prev?: string | null;
  next?: string | null;
  last?: string | null;
}

export interface ExternalVocabulary {
  href: string;
  name: string;
  namespaceUri: string;
  aliasUris: string[];
  sourceUri?: string;
  description?: string;
  createdBy?: string;
  creationDate: string;
}

export interface VocabularySearchItem {
  href: string;
  contentHref: string;
  name: string;
  version: number;
  status: VocabularyStatus;
  latest: boolean;
}

export interface VocabularySearchItemRequest {
  name: string;
  version?: number;
}
