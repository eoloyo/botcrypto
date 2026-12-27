import concurrent.futures
import json
import os
import uuid

from common import (
    API_URL,
    METADATA,
    REPORTS,
    TokenProvider,
    create_direct,
    env_int,
    load_metadata,
    register_external_direct,
    version_direct,
)


def main():
    REPORTS.mkdir(parents=True, exist_ok=True)
    if os.getenv("LOAD_SKIP_SEED") == "1":
        metadata = load_metadata()
        print("Using existing load seed " + metadata["run_id"])
        return
    if METADATA.exists() and os.getenv("LOAD_REUSE_SEED", "1") != "0":
        metadata = load_metadata()
        print("Reusing load seed " + metadata["run_id"])
        return
    run_id = os.getenv("LOAD_RUN_ID", uuid.uuid4().hex[:12])
    vocabulary_count = env_int("LOAD_SEED_VOCABULARIES", 1000)
    version_count = env_int("LOAD_SEED_VERSIONS", 20)
    seed_bytes = env_int("LOAD_SEED_BYTES", 10240)
    parallelism = env_int("LOAD_SEED_PARALLELISM", 4)
    if vocabulary_count < 1 or version_count < 1 or parallelism < 1:
        raise ValueError("Seed counts and parallelism must be positive")
    tokens = TokenProvider()

    def make_vocabulary(index):
        vocabulary_name = "Load" + run_id + "V" + str(index).zfill(4)
        namespace = "https://example.com/" + run_id + "/" + vocabulary_name + "#"
        create_direct(vocabulary_name, namespace, seed_bytes, tokens)
        for version in range(2, version_count + 1):
            version_direct(vocabulary_name, namespace, seed_bytes, tokens, vocabulary_name + "-v" + str(version))
        return vocabulary_name

    names = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=parallelism) as executor:
        for index, vocabulary_name in enumerate(executor.map(make_vocabulary, range(1, vocabulary_count + 1)), start=1):
            names.append(vocabulary_name)
            if index % 25 == 0 or index == vocabulary_count:
                print("Seeded " + str(index) + "/" + str(vocabulary_count) + " vocabularies", flush=True)
    external_name = "Load" + run_id + "External"
    namespace = "https://example.com/" + run_id + "/external#"
    alias = "https://example.com/" + run_id + "/alias#"
    register_external_direct(external_name, namespace, alias, seed_bytes, tokens)
    write_name = "Load" + run_id + "Write"
    write_namespace = "https://example.com/" + run_id + "/" + write_name + "#"
    create_direct(write_name, write_namespace, seed_bytes, tokens, "Load write target")
    metadata = {
        "run_id": run_id,
        "api_url": API_URL,
        "vocabularies": names,
        "versions": version_count,
        "seed_bytes": seed_bytes,
        "external": {"name": external_name, "namespace": namespace, "alias": alias},
        "write_name": write_name,
        "write_namespace": write_namespace,
    }
    METADATA.write_text(json.dumps(metadata, indent=2) + "\n")
    print("Load seed complete: " + run_id)


if __name__ == "__main__":
    main()
