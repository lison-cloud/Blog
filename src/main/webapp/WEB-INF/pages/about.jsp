<%-- The about page (AboutAction). Request attribute: aboutText, the Markdown text in the page's
     language (view.AboutText, src/main/resources/about/), rendered like a post body; its headings
     are <h2> under the page's <h1>. --%>
<fmt:message key="blog.about" var="aboutTitle" />
<template:base htmlTitle="${aboutTitle}">
    <h1 class="page-title"><c:out value="${aboutTitle}" /></h1>
    <div class="card post-markdown about-text">
        ${blog:markdown(aboutText)}
    </div>
</template:base>
