"""AIClient'in AI Service'in her turlu davranisina dayanikliligini test eder."""
import asyncio

import httpx

from app.clients.ai_client import AIClient


def make_client(handler, **kwargs) -> AIClient:
    return AIClient("http://ai-service.test", transport=httpx.MockTransport(handler), **kwargs)


def classify(client: AIClient, text="Python atölyesi"):
    return asyncio.run(client.classify(text))


def test_success_sends_contract_request():
    seen = {}

    def handler(request: httpx.Request):
        seen["path"] = request.url.path
        seen["body"] = request.read().decode()
        # Grup 5'in gonderdigi gercek cevap bicimi
        return httpx.Response(200, json={"predictions": [
            {"category": "TECHNOLOGY", "confidence": 0.91},
            {"category": "CAREER", "confidence": 0.84},
        ]})

    result = classify(make_client(handler))
    assert (result.categories, result.confidence, result.source) == (("TECHNOLOGY", "CAREER"), 0.91, "ai")
    assert seen["path"] == "/ai/classify"
    assert '"text"' in seen["body"]


def test_plain_categories_list_is_accepted():
    body = {"categories": ["TECHNOLOGY", "CAREER"], "confidence": 0.94}
    result = classify(make_client(lambda r: httpx.Response(200, json=body)))
    assert (result.categories, result.confidence) == (("TECHNOLOGY", "CAREER"), 0.94)


def test_empty_predictions_falls_back():
    result = classify(make_client(lambda r: httpx.Response(200, json={"predictions": []})))
    assert result.source == "fallback"


def test_lowercase_category_is_normalized():
    result = classify(make_client(lambda r: httpx.Response(200, json={"categories": ["sport", "Art"]})))
    assert result.categories == ("SPORT", "ART")


def test_list_under_category_key_is_accepted():
    result = classify(make_client(lambda r: httpx.Response(200, json={"category": ["SOCIAL", "SPORT"]})))
    assert result.categories == ("SOCIAL", "SPORT")


def test_list_of_objects_is_accepted():
    body = {"categories": [{"category": "CAREER", "confidence": 0.8}, {"category": "TECHNOLOGY", "confidence": 0.6}]}
    result = classify(make_client(lambda r: httpx.Response(200, json=body)))
    assert (result.categories, result.confidence) == (("CAREER", "TECHNOLOGY"), 0.8)


def test_single_string_category_still_works():
    result = classify(make_client(lambda r: httpx.Response(200, json={"category": "ART", "confidence": 0.5})))
    assert result.categories == ("ART",)


def test_unknown_and_duplicate_categories_are_dropped():
    body = {"categories": ["FOOD", "SPORT", "sport", "ART"]}
    assert classify(make_client(lambda r: httpx.Response(200, json=body))).categories == ("SPORT", "ART")


def test_empty_list_falls_back():
    result = classify(make_client(lambda r: httpx.Response(200, json={"categories": []})))
    assert (result.categories, result.source) == (("OTHER",), "fallback")


def test_default_timeout_is_five_seconds():
    assert AIClient("http://ai-service.test").timeout.read == 5.0


def test_timeout_falls_back():
    def handler(request):
        raise httpx.ReadTimeout("too slow", request=request)

    result = classify(make_client(handler))
    assert (result.categories, result.source) == (("OTHER",), "fallback")


def test_connection_refused_falls_back():
    def handler(request):
        raise httpx.ConnectError("refused", request=request)

    assert classify(make_client(handler)).source == "fallback"


def test_server_error_falls_back():
    assert classify(make_client(lambda r: httpx.Response(500, text="boom"))).source == "fallback"


def test_unknown_category_falls_back():
    result = classify(make_client(lambda r: httpx.Response(200, json={"categories": ["FOOD"], "confidence": 0.9})))
    assert result.categories == ("OTHER",)


def test_non_json_falls_back():
    assert classify(make_client(lambda r: httpx.Response(200, text="not json"))).source == "fallback"


def test_bad_confidence_is_dropped_but_category_kept():
    result = classify(make_client(lambda r: httpx.Response(200, json={"categories": ["ART"], "confidence": 7})))
    assert (result.categories, result.confidence) == (("ART",), None)


def test_empty_text_or_disabled_skips_network():
    def handler(request):
        raise AssertionError("should not call AI")

    assert classify(make_client(handler), text="  ").source == "fallback"
    assert classify(make_client(handler, enabled=False)).source == "fallback"


def test_health_check():
    up = make_client(lambda r: httpx.Response(200, json={"status": "UP"}))
    assert asyncio.run(up.check_health()) == ("UP", None)

    def handler(request):
        raise httpx.ConnectError("refused", request=request)

    assert asyncio.run(make_client(handler).check_health())[0] == "DOWN"
