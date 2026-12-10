#!/usr/bin/env python3
"""Writes the fixtures of the contract tests from the examples of the committed specification.

usage: python3 -I cafe24/spec/tools/contract_fixtures.py   (from the repository root; no network)

Reads   cafe24/spec/admin-2026-09-01.json
Writes  cafe24/src/test/resources/contract/<scenario>/NN-request.json, NN-response.json, source.txt

Every response starts as the example the reference shows for the operation. What is changed in it is
written here and repeated in the scenario's source.txt: the IDs and texts the scenario needs, and the
sub-resources of "embed", which the reference never shows inside their parent (they are the examples
of the sub-resource operations, put where "embed" puts them). A response the reference has no example
for (an error) is the error example of the same page.

The requests are what the adapter is expected to send; the contract tests compare them.
"""
import copy
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SPEC = os.path.join(ROOT, "spec", "admin-2026-09-01.json")
OUT = os.path.join(ROOT, "src", "test", "resources", "contract")
DOCS = "https://apidocs.cafe24.com/en/docs/admin"
READ = "2026-12-09"
VERSION = {"X-Cafe24-Api-Version": "2026-09-01"}
API = "/api/v2/admin"

PATHS = json.load(open(SPEC, encoding="utf-8"))["paths"]


def example(path, method, status="200"):
    media = PATHS[path][method]["responses"][status]["content"]["application/json"]
    return copy.deepcopy(media["example"])


def operation(path, method):
    return PATHS[path][method]["operationId"]


class Scenario:
    def __init__(self, name):
        self.name = name
        self.pairs = []
        self.sources = []

    def add(self, method, path, response, source, query=None, body=None, status=200):
        request = {"method": method, "path": API + path, "headers": VERSION}
        if query is not None:
            request["query"] = query
        if body is not None:
            request["body"] = body
        self.pairs.append((request, {"status": status, "body": response}))
        self.sources.append(source)

    def write(self):
        directory = os.path.join(OUT, self.name)
        os.makedirs(directory, exist_ok=True)
        for number, (request, response) in enumerate(self.pairs, 1):
            for kind, content in (("request", request), ("response", response)):
                with open(os.path.join(directory, "%02d-%s.json" % (number, kind)), "w", encoding="utf-8") as out:
                    json.dump(content, out, ensure_ascii=False, indent=1, sort_keys=True)
                    out.write("\n")
        with open(os.path.join(directory, "source.txt"), "w", encoding="utf-8") as out:
            out.write("Written by cafe24/spec/tools/contract_fixtures.py from cafe24/spec/admin-2026-09-01.json. No response was recorded from a mall.\n")
            for number, source in enumerate(self.sources, 1):
                out.write("%02d-response.json: %s\n" % (number, source))


def docs(path, method, changed=None, status="200"):
    text = "docs %s %s (the %s example of %s)" % (DOCS, READ, status, operation(path, method))
    return text + ("; changed: " + changed if changed else "")


def not_found(path, method):
    return example(path, method, "404"), docs(path, method, status="404")


# --- resources ---

SEED_PRODUCT = 20
NEW_PRODUCT = 28
NEW_VARIANT = "P00000BB000A"
SEED_VARIANT = "P000000R000C"
SAMPLE_TITLE = "sdk-contract-product"
SEED_ORDER = "20170710-0000013"
SEED_ORDER_DATE = "2026-12-01T10:00:00+09:00"
CANCELLABLE_ORDER = "20190805-0000011"
UNSHIPPED_ORDER = "20180627-0000017"
SHIPMENT = "D-20180627-0000017-00"
EMBED_ORDER = "items,receivers,buyer"


def shops(scenario):
    scenario.add("GET", "/shops", example("/shops", "get"), docs("/shops", "get"))


def seed_product():
    product = example("/products/{product_no}", "get")["product"]
    product["variants"] = example("/products/{product_no}/variants", "get")["variants"]
    return product


SEED_PRODUCT_SOURCE = docs("/products/{product_no}", "get",
                           "\"variants\" added: the example of getProductsByProductNoVariants, where embed=variants puts it")


def new_variant(sku):
    variant = example("/products/{product_no}/variants", "get")["variants"][0]
    variant.update({"variant_code": NEW_VARIANT, "custom_variant_code": sku, "options": None, "quantity": 0,
                    "use_inventory": "T" if sku else "F"})
    return variant


def new_product(title=SAMPLE_TITLE, sku=""):
    product = example("/products/{product_no}", "get")["product"]
    product.update({"product_no": NEW_PRODUCT, "product_code": "P00000BB", "product_name": title,
                    "description": "<p>sdk-contract</p>", "display": "T", "selling": "T", "price": "11000.00",
                    "supply_price": "9000.00", "has_option": "F", "variants": [new_variant(sku)]})
    return product


NEW_PRODUCT_SOURCE = docs("/products/{product_no}", "get",
                          "the product the scenario created (product_no, product_code, product_name, description, display, "
                          "selling, price, supply_price, has_option); \"variants\" added: one element of the example of "
                          "getProductsByProductNoVariants with the new variant_code, without options, as a product without "
                          "options is assumed to have one variant")


def read_product(scenario, product_no, product, source):
    scenario.add("GET", "/products/%s" % product_no, {"product": product}, source, query={"embed": "variants"})


def create_product(scenario):
    """What products().create sends for the sample product: the product, a read, the update of its one variant."""
    shops(scenario)
    created = example("/products", "post", "201")
    created["product"].update({"product_no": NEW_PRODUCT, "product_code": "P00000BB", "product_name": SAMPLE_TITLE,
                               "description": "<p>sdk-contract</p>", "price": "11000.00", "supply_price": "9000.00"})
    scenario.add("POST", "/products", created,
                 docs("/products", "post", "product_no, product_code, product_name, description, price, supply_price", "201"),
                 body={"request": {"product_name": SAMPLE_TITLE, "description": "<p>sdk-contract</p>", "price": "11000.00",
                                   "display": "T", "selling": "T", "supply_price": "9000.00"}}, status=201)
    read_product(scenario, NEW_PRODUCT, new_product(), NEW_PRODUCT_SOURCE)
    put_variant(scenario, {"custom_variant_code": "sdk-contract-sku", "use_inventory": "T"}, "sdk-contract-sku")


def put_variant(scenario, change, sku):
    path = "/products/{product_no}/variants/{variant_code}"
    updated = example(path, "put")
    updated["variant"].update({"variant_code": NEW_VARIANT, "custom_variant_code": sku, "additional_amount": "0.00",
                               "selling": "T", "options": None})
    updated["variant"]["inventories"].update({"variant_code": NEW_VARIANT, "quantity": 0, "use_inventory": "T"})
    scenario.add("PUT", "/products/%d/variants/%s" % (NEW_PRODUCT, NEW_VARIANT), updated,
                 docs(path, "put", "variant_code, custom_variant_code, additional_amount, selling, options, inventories.quantity"),
                 body={"request": change})


def delete_product(scenario):
    scenario.add("DELETE", "/products/%d" % NEW_PRODUCT, example("/products/{product_no}", "delete"),
                 docs("/products/{product_no}", "delete"))


def inventory(quantity):
    stock = example("/products/{product_no}/variants/{variant_code}/inventories", "get")
    stock["inventory"].update({"variant_code": NEW_VARIANT, "quantity": quantity})
    return stock


def read_inventory(scenario, quantity):
    path = "/products/{product_no}/variants/{variant_code}/inventories"
    scenario.add("GET", "/products/%d/variants/%s/inventories" % (NEW_PRODUCT, NEW_VARIANT), inventory(quantity),
                 docs(path, "get", "variant_code, quantity"))


def write_inventory(scenario, request, quantity):
    path = "/products/{product_no}/variants/{variant_code}/inventories"
    scenario.add("PUT", "/products/%d/variants/%s/inventories" % (NEW_PRODUCT, NEW_VARIANT), inventory(quantity),
                 docs(path, "put", "replaced by the get example with variant_code and the new quantity"),
                 body={"request": request})


def order(order_id, canceled="F"):
    found = example("/orders/{order_id}", "get")["order"]
    found.update({"order_id": order_id, "order_date": SEED_ORDER_DATE, "canceled": canceled,
                  "cancel_date": "2026-12-02T09:00:00+09:00" if canceled == "T" else None})
    found["items"] = example("/orders/{order_id}/items", "get")["items"]
    found["buyer"] = example("/orders/{order_id}/buyer", "get")["buyer"]
    found["receivers"] = example("/orders/{order_id}/receivers", "get")["receivers"]
    return found


ORDER_SOURCE = docs("/orders/{order_id}", "get",
                    "order_id, order_date, canceled, cancel_date; \"items\", \"buyer\" and \"receivers\" added: the examples of "
                    "getOrdersByOrderIdItems, getOrdersByOrderIdBuyer and getOrdersByOrderIdReceivers, where embed puts them")


def read_order(scenario, order_id, canceled="F"):
    scenario.add("GET", "/orders/%s" % order_id, {"order": order(order_id, canceled)}, ORDER_SOURCE, query={"embed": EMBED_ORDER})


def list_orders(scenario, start, end):
    window = {"start_date": start, "end_date": end}
    listed = example("/orders", "get")
    for number, found in enumerate(listed["orders"]):
        found.update({"order_id": "20261201-%07d" % (number + 13), "order_date": SEED_ORDER_DATE})
        found["items"] = example("/orders/{order_id}/items", "get")["items"]
    scenario.add("GET", "/orders/count", {"count": len(listed["orders"])},
                 docs("/orders/count", "get", "count: the number of orders of the next response"), query=window)
    scenario.add("GET", "/orders", listed,
                 docs("/orders", "get", "order_id and order_date of each order; \"items\" added: the example of getOrdersByOrderIdItems"),
                 query=dict(window, embed=EMBED_ORDER, limit="10", offset="0"))


def list_products(scenario, since, limit, numbers):
    listed = example("/products", "get")
    template = listed["products"][0]
    listed["products"] = []
    for number in numbers:
        product = copy.deepcopy(template)
        product.update({"product_no": number, "product_code": "P00000%02d" % number})
        product["variants"] = example("/products/{product_no}/variants", "get")["variants"]
        listed["products"].append(product)
    scenario.add("GET", "/products", listed,
                 docs("/products", "get", "the first product of the example, once per product_no %s; \"variants\" added: the example "
                                          "of getProductsByProductNoVariants" % numbers),
                 query={"since_product_no": str(since), "embed": "variants", "limit": str(limit)})


# --- scenarios ---

def scenarios():
    s = Scenario("product-create-get-delete")
    create_product(s)
    read_product(s, NEW_PRODUCT, new_product(sku="sdk-contract-sku"), NEW_PRODUCT_SOURCE)
    delete_product(s)
    missing, source = not_found("/products/{product_no}", "get")
    s.add("GET", "/products/%d" % NEW_PRODUCT, missing, source, query={"embed": "variants"}, status=404)
    yield s

    s = Scenario("product-update")
    create_product(s)
    title = SAMPLE_TITLE + " updated"
    updated = example("/products/{product_no}", "put")
    updated["product"].update({"product_no": NEW_PRODUCT, "product_name": title})
    s.add("PUT", "/products/%d" % NEW_PRODUCT, updated, docs("/products/{product_no}", "put", "product_no, product_name"),
          body={"request": {"product_name": title}})
    read_product(s, NEW_PRODUCT, new_product(title, "sdk-contract-sku"), NEW_PRODUCT_SOURCE)
    read_product(s, NEW_PRODUCT, new_product(title, "sdk-contract-sku"), NEW_PRODUCT_SOURCE)
    delete_product(s)
    yield s

    s = Scenario("product-list")
    shops(s)
    list_products(s, 0, 10, [20, 24, 28])
    yield s

    s = Scenario("product-create-foreign-extension")
    create_product(s)
    delete_product(s)
    yield s

    s = Scenario("variant-list-get")
    shops(s)
    read_product(s, SEED_PRODUCT, seed_product(), SEED_PRODUCT_SOURCE)
    read_product(s, SEED_PRODUCT, seed_product(), SEED_PRODUCT_SOURCE)
    yield s

    s = Scenario("variant-update")
    create_product(s)
    read_product(s, NEW_PRODUCT, new_product(sku="sdk-contract-sku"), NEW_PRODUCT_SOURCE)
    put_variant(s, {"custom_variant_code": "sdk-contract-sku-updated"}, "sdk-contract-sku-updated")
    read_product(s, NEW_PRODUCT, new_product(sku="sdk-contract-sku-updated"), NEW_PRODUCT_SOURCE)
    delete_product(s)
    yield s

    s = Scenario("inventory-get")
    shops(s)
    read_product(s, SEED_PRODUCT, seed_product(), SEED_PRODUCT_SOURCE)
    path = "/products/{product_no}/variants/{variant_code}/inventories"
    s.add("GET", "/products/%d/variants/%s/inventories" % (SEED_PRODUCT, SEED_VARIANT), example(path, "get"), docs(path, "get"))
    yield s

    s = Scenario("inventory-set")
    create_product(s)
    read_inventory(s, 0)
    write_inventory(s, {"quantity": 7}, 7)
    read_inventory(s, 7)
    delete_product(s)
    yield s

    s = Scenario("inventory-adjust")
    create_product(s)
    read_inventory(s, 0)
    write_inventory(s, {"quantity": 5}, 5)
    write_inventory(s, {"quantity_delta": 3}, 8)
    write_inventory(s, {"quantity_delta": -2}, 6)
    read_inventory(s, 6)
    delete_product(s)
    yield s

    s = Scenario("order-get")
    read_order(s, SEED_ORDER)
    yield s

    # "Now" of the contract backend is 2026-12-09 12:00:00 in Seoul; a window is three months less a day
    s = Scenario("order-list")
    list_orders(s, "2026-09-10 12:00:00", "2026-12-09 12:00:00")
    yield s

    s = Scenario("order-list-created-after")
    read_order(s, SEED_ORDER)
    list_orders(s, "2026-12-01 09:59:59", "2026-12-09 12:00:00")
    yield s

    s = Scenario("order-list-created-before")
    read_order(s, SEED_ORDER)
    list_orders(s, "2026-09-02 10:00:01", "2026-12-01 10:00:01")
    yield s

    # The filter is refused after the scenario has read the seeded order
    for refused in ("order-list-updated-after", "order-list-updated-before", "order-list-status"):
        s = Scenario(refused)
        read_order(s, SEED_ORDER)
        yield s

    s = Scenario("order-cancel")
    path = "/orders/{order_id}/cancellation"
    s.add("POST", "/orders/%s/cancellation" % CANCELLABLE_ORDER, example(path, "post", "201"), docs(path, "post", status="201"),
          body={"request": {"status": "canceled", "payment_gateway_cancel": "F", "reason": "sdk-contract-cancel",
                            "recover_inventory": "T"}}, status=201)
    read_order(s, CANCELLABLE_ORDER, "T")
    read_order(s, CANCELLABLE_ORDER, "T")
    yield s

    path = "/orders/{order_id}/shipments"
    s = Scenario("fulfillment-list")
    shipped = example(path, "get")
    for shipment in shipped["shipments"]:
        shipment["order_id"] = SEED_ORDER
    s.add("GET", "/orders/%s/shipments" % SEED_ORDER, shipped, docs(path, "get", "order_id"))
    yield s

    s = Scenario("fulfillment-create-update-tracking")
    created = example(path, "post", "201")
    created["shipments"][0]["tracking_no"] = "sdk-contract-101080903"
    s.add("POST", "/orders/%s/shipments" % UNSHIPPED_ORDER, created, docs(path, "post", "tracking_no", "201"),
          body={"request": {"tracking_no": "sdk-contract-101080903", "shipping_company_code": "0001", "status": "shipping"}},
          status=201)
    s.add("GET", "/orders/%s/shipments" % UNSHIPPED_ORDER, example(path, "get"), docs(path, "get"))
    path = "/orders/{order_id}/shipments/{shipping_code}"
    changed = example(path, "put")
    changed["shipment"].update({"tracking_no": "sdk-contract-101080904", "shipping_company_code": "0001",
                                "status_additional_info": None})
    s.add("PUT", "/orders/%s/shipments/%s" % (UNSHIPPED_ORDER, SHIPMENT), changed,
          docs(path, "put", "tracking_no, shipping_company_code, status_additional_info: the example shows a change of "
                            "status, which carries no tracking number"),
          body={"request": {"tracking_no": "sdk-contract-101080904", "shipping_company_code": "0001"}})
    yield s

    s = Scenario("customer-get")
    path = "/customersprivacy/{member_id}"
    s.add("GET", "/customersprivacy/sampleid", example(path, "get"), docs(path, "get"))
    yield s

    s = Scenario("customer-list")
    s.add("GET", "/customersprivacy", example("/customersprivacy", "get"), docs("/customersprivacy", "get"), query={"limit": "10"})
    yield s

    s = Scenario("store-get")
    shops(s)
    yield s

    s = Scenario("paging-pages-and-list-all")
    shops(s)
    for _ in range(2):
        list_products(s, 0, 2, [20, 24])
        list_products(s, 24, 2, [28])
    yield s

    s = Scenario("paging-list-all-first-item")
    shops(s)
    list_products(s, 0, 2, [20, 24])
    yield s

    s = Scenario("paging-oversized-page")
    shops(s)
    list_products(s, 0, 100, [20, 24, 28])
    yield s

    s = Scenario("error-get-missing-product")
    shops(s)
    missing, source = not_found("/products/{product_no}", "get")
    s.add("GET", "/products/999999", missing, source, query={"embed": "variants"}, status=404)
    yield s

    # The product exists; the adapter reads a variant from its product and finds no such variant_code
    s = Scenario("error-get-missing-variant")
    shops(s)
    read_product(s, SEED_PRODUCT, seed_product(), SEED_PRODUCT_SOURCE)
    yield s

    s = Scenario("error-get-missing-order")
    missing, source = not_found("/orders/{order_id}", "get")
    s.add("GET", "/orders/20991231-0000001", missing, source, query={"embed": EMBED_ORDER}, status=404)
    yield s

    s = Scenario("error-get-missing-customer")
    missing, source = not_found("/customersprivacy/{member_id}", "get")
    s.add("GET", "/customersprivacy/sdk-contract-missing", missing, source, status=404)
    yield s

    s = Scenario("error-update-missing-product")
    shops(s)
    missing, source = not_found("/products/{product_no}", "put")
    s.add("PUT", "/products/999999", missing, source, body={"request": {"product_name": "sdk-contract-missing"}}, status=404)
    yield s

    s = Scenario("error-delete-missing-product")
    missing, source = not_found("/products/{product_no}", "delete")
    s.add("DELETE", "/products/999999", missing, source, status=404)
    yield s


if __name__ == "__main__":
    written = 0
    for scenario in scenarios():
        scenario.write()
        written += len(scenario.pairs)
    print("wrote %d request and response pairs" % written)
