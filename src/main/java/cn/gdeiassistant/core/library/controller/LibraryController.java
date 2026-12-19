package cn.gdeiassistant.core.library.controller;

import cn.gdeiassistant.common.exception.commonexception.NetWorkTimeoutException;
import cn.gdeiassistant.common.exception.commonexception.ServerErrorException;
import cn.gdeiassistant.common.exception.queryexception.ErrorQueryConditionException;
import cn.gdeiassistant.common.pojo.entity.Book;
import cn.gdeiassistant.common.pojo.entity.CollectionDetail;
import cn.gdeiassistant.common.pojo.result.DataJsonResult;
import cn.gdeiassistant.common.pojo.result.JsonResult;
import cn.gdeiassistant.core.bookquery.service.BookQueryService;
import cn.gdeiassistant.core.collectionquery.pojo.CollectionQueryResult;
import cn.gdeiassistant.core.collectionquery.service.CollectionQueryService;
import jakarta.servlet.http.HttpServletRequest;
import cn.gdeiassistant.common.i18n.MessageCatalog;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import cn.gdeiassistant.common.i18n.Messages;

@RestController
@RequestMapping("/api/library")
public class LibraryController {

    private final CollectionQueryService collectionQueryService;

    private final BookQueryService bookQueryService;

    public LibraryController(CollectionQueryService collectionQueryService, BookQueryService bookQueryService) {
        this.collectionQueryService = collectionQueryService;
        this.bookQueryService = bookQueryService;
    }

    /**
     * 图书馆检索。GET /api/library/search?keyword=xxx&page=1
     */
    @RequestMapping(value = "/search", method = RequestMethod.GET)
    public DataJsonResult<CollectionQueryResult> search(HttpServletRequest request,
                                                        @RequestParam("keyword") String keyword,
                                                        @RequestParam(value = "page", defaultValue = "1") Integer page)
            throws NetWorkTimeoutException, ServerErrorException, ErrorQueryConditionException {
        if (page == null || page < 1) {
            page = 1;
        }
        CollectionQueryResult result = collectionQueryService.collectionQuery(
                (String) request.getAttribute("sessionId"), page, keyword);
        if (result == null || result.getCollectionList() == null) {
            result = new CollectionQueryResult();
            result.setSumPage(0);
            result.setCollectionList(java.util.Collections.emptyList());
        }
        return new DataJsonResult<>(true, result);
    }

    /**
     * 图书馆详情。GET /api/library/detail?detailURL=xxx
     */
    @RequestMapping(value = "/detail", method = RequestMethod.GET)
    public DataJsonResult<CollectionDetail> detail(HttpServletRequest request,
                                                   @RequestParam("detailURL") String detailURL)
            throws NetWorkTimeoutException, ServerErrorException {
        CollectionDetail detail = collectionQueryService.getCollectionDetailByDetailURL(
                (String) request.getAttribute("sessionId"), detailURL);
        return new DataJsonResult<>(true, detail);
    }

    /**
     * 我的借阅。POST /api/library/borrow，凭证只放在 JSON 请求体
     */
    @RequestMapping(value = "/borrow", method = RequestMethod.POST)
    public DataJsonResult<List<Book>> getBorrow(HttpServletRequest request,
                                                @RequestBody cn.gdeiassistant.common.pojo.dto.PasswordRequest body) throws Exception {
        String sessionId = (String) request.getAttribute("sessionId");
        String pwd = body.password() == null ? "" : body.password();
        List<Book> list = bookQueryService.getBorrowedBooks(sessionId, pwd);
        return new DataJsonResult<>(true, list);
    }

    /**
     * 图书续借。POST /api/library/renew，body: { sn, code, password }
     */
    @RequestMapping(value = "/renew", method = RequestMethod.POST)
    public JsonResult renew(HttpServletRequest request, @RequestBody LibraryRenewRequest body) throws Exception {
        String sn = body != null ? body.getSn() : null;
        String code = body != null ? body.getCode() : null;
        String password = body != null ? body.getPassword() : null;
        if (sn == null || sn.isEmpty() || code == null || code.isEmpty()) {
            return new JsonResult(false, Messages.forLanguage("library.renew.missingIdentifier", request.getHeader("Accept-Language")));
        }
        if (password == null || password.isEmpty()) {
            return new JsonResult(false, Messages.forLanguage("library.password.required", request.getHeader("Accept-Language")));
        }
        String sessionId = (String) request.getAttribute("sessionId");
        // OPAC 要求先拉取借阅页以建立会话并校验图书馆密码，再发起续借。
        bookQueryService.getBorrowedBooks(sessionId, password);
        bookQueryService.renewBook(sessionId, sn, code);
        return new JsonResult(true);
    }

    public static class LibraryRenewRequest {
        private String sn;
        private String code;
        private String password;

        public String getSn() {
            return sn;
        }

        public void setSn(String sn) {
            this.sn = sn;
        }

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }
}
