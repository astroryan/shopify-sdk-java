"""Rebuilds the stored Shopify GraphQL schema files from Shopify's public introspection endpoints.

    python3 -I shopify/spec/tools/fetch_schema.py [--version 2026-10] [--cache DIR]

Sends one introspection query per API (Admin, Storefront) to the proxies that the API explorers on
shopify.dev use, one after the other with a pause, and writes shopify/spec/<api>-<version>.json:
the introspection result as the server gave it, one type per line so that a schema update shows as
changed lines. With --cache the raw responses are kept in DIR and a second run does not fetch again.
It stops at the first HTTP or GraphQL error. Only this script uses the network; a build never does.
"""
import argparse
import hashlib
import json
import os
import sys
import time
import urllib.request

ENDPOINT = 'https://shopify.dev/{api}-graphql-direct-proxy/{version}'
APIS = ('admin', 'storefront')
PAUSE_SECONDS = 5

TYPE_REF = 'kind name ' + 'ofType { kind name ' * 7 + '}' * 7
QUERY = '''
query IntrospectionQuery {
  __schema {
    queryType { name }
    mutationType { name }
    subscriptionType { name }
    types {
      kind name description specifiedByURL isOneOf
      fields(includeDeprecated: true) {
        name description isDeprecated deprecationReason
        args(includeDeprecated: true) { ...InputValue }
        type { ...TypeRef }
      }
      inputFields(includeDeprecated: true) { ...InputValue }
      interfaces { ...TypeRef }
      enumValues(includeDeprecated: true) { name description isDeprecated deprecationReason }
      possibleTypes { ...TypeRef }
    }
    directives {
      name description isRepeatable locations
      args(includeDeprecated: true) { ...InputValue }
    }
  }
}
fragment InputValue on __InputValue {
  name description defaultValue isDeprecated deprecationReason
  type { ...TypeRef }
}
fragment TypeRef on __Type { %s }
''' % TYPE_REF


def fetch(api, version, cache):
    cached = os.path.join(cache, '%s-%s.raw.json' % (api, version)) if cache else None
    if cached and os.path.exists(cached):
        with open(cached, 'rb') as f:
            return f.read(), True
    request = urllib.request.Request(
        ENDPOINT.format(api=api, version=version),
        data=json.dumps({'query': QUERY}).encode('utf-8'),
        headers={'Content-Type': 'application/json', 'Accept': 'application/json',
                 'User-Agent': 'commerce-sdk-schema-fetch/2.0 (one introspection query per API)'},
        method='POST')
    with urllib.request.urlopen(request, timeout=300) as response:
        if response.status != 200:
            sys.exit('%s: HTTP %s' % (api, response.status))
        body = response.read()
    if cached:
        os.makedirs(cache, exist_ok=True)
        with open(cached, 'wb') as f:
            f.write(body)
    return body, False


def dump(value):
    return json.dumps(value, ensure_ascii=False, separators=(',', ':'))


def write(path, schema):
    """One type and one directive per line; everything else as the server ordered it."""
    lines = ['{"data":{"__schema":{']
    for key in ('queryType', 'mutationType', 'subscriptionType'):
        lines.append('%s:%s,' % (dump(key), dump(schema.get(key))))
    for key in ('types', 'directives'):
        lines.append('%s:[' % dump(key))
        items = schema[key]
        for index, item in enumerate(items):
            lines.append(dump(item) + (',' if index < len(items) - 1 else ''))
        lines.append(']' + (',' if key == 'types' else ''))
    lines.append('}}}')
    data = ('\n'.join(lines) + '\n').encode('utf-8')
    json.loads(data)
    with open(path, 'wb') as f:
        f.write(data)
    return data


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--version', default='2026-10')
    parser.add_argument('--cache')
    args = parser.parse_args()
    spec = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    fetched = False
    for api in APIS:
        if fetched:
            time.sleep(PAUSE_SECONDS)
        body, from_cache = fetch(api, args.version, args.cache)
        fetched = not from_cache
        result = json.loads(body)
        if result.get('errors') or not result.get('data'):
            sys.exit('%s: the endpoint answered with errors: %s' % (api, dump(result.get('errors'))[:2000]))
        schema = result['data']['__schema']
        path = os.path.join(spec, '%s-%s.json' % (api, args.version))
        data = write(path, schema)
        types = [t for t in schema['types'] if not t['name'].startswith('__')]
        print('%s %s: %d types, %d directives, %d bytes, sha256 %s%s' % (
            api, args.version, len(types), len(schema['directives']), len(data),
            hashlib.sha256(data).hexdigest(), ' (from cache)' if from_cache else ''))


if __name__ == '__main__':
    main()
