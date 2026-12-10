package dk.game.market;

import dk.game.account.AccountPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/villages/{villageId}/market")
public class MarketController {

    private final MarketService market;

    public MarketController(MarketService market) {
        this.market = market;
    }

    public record AcceptRequest(Integer lots) {
    }

    @GetMapping
    public MarketService.MarketView view(@AuthenticationPrincipal AccountPrincipal principal,
                                         @PathVariable long villageId) {
        return market.view(principal.accountId(), villageId);
    }

    @PostMapping("/send")
    public MarketService.MarketView send(@AuthenticationPrincipal AccountPrincipal principal,
                                         @PathVariable long villageId,
                                         @RequestBody MarketService.SendRequest body) {
        return market.send(principal.accountId(), villageId, body);
    }

    @PostMapping("/offers")
    public MarketService.MarketView createOffer(@AuthenticationPrincipal AccountPrincipal principal,
                                                @PathVariable long villageId,
                                                @RequestBody MarketService.OfferRequest body) {
        return market.createOffer(principal.accountId(), villageId, body);
    }

    @DeleteMapping("/offers/{offerId}")
    public MarketService.MarketView cancelOffer(@AuthenticationPrincipal AccountPrincipal principal,
                                                @PathVariable long villageId, @PathVariable long offerId) {
        return market.cancelOffer(principal.accountId(), villageId, offerId);
    }

    @PostMapping("/offers/{offerId}/accept")
    public MarketService.MarketView accept(@AuthenticationPrincipal AccountPrincipal principal,
                                           @PathVariable long villageId, @PathVariable long offerId,
                                           @RequestBody(required = false) AcceptRequest body) {
        return market.acceptOffer(principal.accountId(), villageId, offerId, body == null ? null : body.lots());
    }
}
