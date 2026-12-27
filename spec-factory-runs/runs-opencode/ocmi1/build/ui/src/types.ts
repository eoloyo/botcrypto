export type Status = "ACTIVE" | "DEPRECATED";

export interface Issue {
  type?: string;
  detail?: string;
  in?: string;
  name?: string;
  location?: string;
}

export interface ValidationWarning {
  code: string;
  description: string;
  location: string;
}

export interface Vocabulary {
  href: string;
  contentHref: string;
  name: string;
  version: number;
  description: string;
  status: Status;
  createdBy: string;
  creationDate: string;
  lastUpdateDate: string;
}

export interface VocabularyVersion {
  href: string;
  contentHref: string;
  latestVersionHref: string;
  name: string;
  version: number;
  description: string;
  changelog: string;
  status: Status;
  createdBy: string;
  creationDate: string;
  lastUpdateDate: string;
  validationWarnings?: ValidationWarning[];
}

export interface ExternalVocabulary {
  href: string;
  name: string;
  namespaceUri: string;
  aliasUris: string[];
  sourceUri?: string;
  description?: string;
  createdBy: string;
  creationDate: string;
}

export interface Page<T> {
  page: number;
  totalPages: number;
  total: number;
  pageSize: number;
  self?: string;
  first?: string;
  prev?: string;
  next?: string;
  last?: string;
  items: T[];
}

export interface Problem {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  issues?: Issue[];
  truncated?: boolean;
}
